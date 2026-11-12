//! JNI bridge for `io.screenmirror.usb.UvcNative`. One stream at a time (RN-10).
//! The stream thread keeps only the newest complete frame (lowest latency);
//! Kotlin pulls it with `nextFrame`.

pub mod frame;
#[cfg(unix)]
mod usbfs;

#[cfg(unix)]
mod bridge {
    use crate::frame::{FrameAssembler, MAX_FRAME_BYTES};
    use crate::usbfs;
    use jni::objects::{JByteArray, JClass};
    use jni::sys::{jboolean, jint, jstring, JNI_FALSE, JNI_TRUE};
    use jni::JNIEnv;
    use std::sync::atomic::{AtomicBool, Ordering};
    use std::sync::{Arc, Condvar, Mutex, MutexGuard};
    use std::thread::JoinHandle;
    use std::time::Duration;

    /// Largest single iso packet: SuperSpeed 1024 bytes × 16 burst × 3 mult.
    const MAX_ISO_PACKET: usize = 48 * 1024;
    /// Largest bulk payload buffer we accept (usbfs default budget is 16 MiB total).
    const MAX_BULK_PAYLOAD: usize = 2 * 1024 * 1024;

    #[derive(Default)]
    struct Slot {
        data: Vec<u8>,
        ready: bool,
        done: bool,
    }

    struct Shared {
        slot: Mutex<Slot>,
        cv: Condvar,
        stop: AtomicBool,
    }

    static STREAM: Mutex<Option<(Arc<Shared>, JoinHandle<()>)>> = Mutex::new(None);
    /// Why the last stream ended, shown in the app so field failures are diagnosable without adb.
    static LAST_ERROR: Mutex<Option<String>> = Mutex::new(None);

    fn lock<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
        m.lock().unwrap_or_else(|e| e.into_inner())
    }

    fn log_error(msg: &str) {
        #[cfg(target_os = "android")]
        {
            #[link(name = "log")]
            extern "C" {
                fn __android_log_write(prio: i32, tag: *const libc::c_char, text: *const libc::c_char) -> i32;
            }
            let text = std::ffi::CString::new(msg.replace('\0', "")).unwrap_or_default();
            // SAFETY: both pointers are valid NUL-terminated strings for the duration of the call.
            unsafe { __android_log_write(6, c"uvcstream".as_ptr(), text.as_ptr()) };
        }
        #[cfg(not(target_os = "android"))]
        eprintln!("uvcstream: {msg}");
    }

    fn validate(fd: jint, endpoint: jint, packet_size: jint, iso: bool, max_frame: jint) -> Option<usbfs::Config> {
        let packet_size = usize::try_from(packet_size).ok()?;
        let limit = if iso { MAX_ISO_PACKET } else { MAX_BULK_PAYLOAD };
        let ok = fd >= 0
            && (0x81..=0x8F).contains(&endpoint) // IN endpoints only
            && (1..=limit).contains(&packet_size)
            && (1..=MAX_FRAME_BYTES as jint).contains(&max_frame);
        ok.then_some(usbfs::Config { endpoint: endpoint as u8, iso, packet_size })
    }

    #[no_mangle]
    pub extern "system" fn Java_io_screenmirror_usb_UvcNative_start(
        _env: JNIEnv,
        _class: JClass,
        fd: jint,
        endpoint: jint,
        packet_size: jint,
        iso: jboolean,
        max_frame: jint,
    ) -> jboolean {
        let mut current = lock(&STREAM);
        if current.is_some() {
            return JNI_FALSE; // caller must stop() first
        }
        let Some(cfg) = validate(fd, endpoint, packet_size, iso != 0, max_frame) else {
            log_error("start: invalid arguments");
            *lock(&LAST_ERROR) = Some(format!("invalid arguments (endpoint {endpoint:#x}, packet {packet_size}, iso {iso}, max frame {max_frame})"));
            return JNI_FALSE;
        };
        *lock(&LAST_ERROR) = None;
        let shared = Arc::new(Shared { slot: Mutex::default(), cv: Condvar::new(), stop: AtomicBool::new(false) });
        let worker = shared.clone();
        let spawned = std::thread::Builder::new().name("uvc-stream".into()).spawn(move || {
            let mut assembler = FrameAssembler::new(max_frame as usize);
            let result = usbfs::stream(fd, cfg, &worker.stop, |payload| {
                assembler.push(payload, &mut |f| {
                    let mut s = lock(&worker.slot);
                    s.data.clear();
                    s.data.extend_from_slice(f);
                    s.ready = true;
                    worker.cv.notify_one();
                })
            });
            if let Err(e) = result {
                log_error(&format!("stream ended: {e}"));
                *lock(&LAST_ERROR) = Some(e.to_string());
            }
            lock(&worker.slot).done = true;
            worker.cv.notify_all();
        });
        match spawned {
            Ok(handle) => {
                *current = Some((shared, handle));
                JNI_TRUE
            }
            Err(_) => JNI_FALSE,
        }
    }

    /// Reason the last stream ended or failed to start, or null.
    #[no_mangle]
    pub extern "system" fn Java_io_screenmirror_usb_UvcNative_lastError(env: JNIEnv, _class: JClass) -> jstring {
        match lock(&LAST_ERROR).clone() {
            Some(msg) => env.new_string(msg).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut()),
            None => std::ptr::null_mut(),
        }
    }

    /// >0 bytes copied · 0 timeout · -1 stopped/error · -2 buffer too small (frame dropped).
    #[no_mangle]
    pub extern "system" fn Java_io_screenmirror_usb_UvcNative_nextFrame(
        env: JNIEnv,
        _class: JClass,
        buf: JByteArray,
        timeout_ms: jint,
    ) -> jint {
        let Some(shared) = lock(&STREAM).as_ref().map(|(s, _)| s.clone()) else { return -1 };
        let timeout = Duration::from_millis(timeout_ms.clamp(0, 5_000) as u64);
        let slot = lock(&shared.slot);
        let (mut slot, _) = shared
            .cv
            .wait_timeout_while(slot, timeout, |s| !s.ready && !s.done)
            .unwrap_or_else(|e| e.into_inner());
        if !slot.ready {
            return if slot.done { -1 } else { 0 };
        }
        slot.ready = false;
        let capacity = env.get_array_length(&buf).unwrap_or(0).max(0) as usize;
        if slot.data.len() > capacity {
            return -2;
        }
        // SAFETY: u8 and i8 (jbyte) have identical size and alignment.
        let bytes = unsafe { std::slice::from_raw_parts(slot.data.as_ptr().cast::<i8>(), slot.data.len()) };
        match env.set_byte_array_region(&buf, 0, bytes) {
            Ok(()) => slot.data.len() as jint,
            Err(_) => -1,
        }
    }

    /// Idempotent. Blocks until the stream thread has released every URB, so the
    /// caller may safely close the USB connection afterwards.
    #[no_mangle]
    pub extern "system" fn Java_io_screenmirror_usb_UvcNative_stop(_env: JNIEnv, _class: JClass) {
        let Some((shared, handle)) = lock(&STREAM).take() else { return };
        shared.stop.store(true, Ordering::Relaxed);
        let _ = handle.join();
    }

    #[cfg(test)]
    mod tests {
        use super::*;

        #[test]
        fn validate_rejects_hostile_or_nonsense_arguments() {
            assert!(validate(3, 0x81, 3072, true, 1 << 20).is_some());
            assert!(validate(-1, 0x81, 3072, true, 1 << 20).is_none()); // bad fd
            assert!(validate(3, 0x01, 3072, true, 1 << 20).is_none()); // OUT endpoint
            assert!(validate(3, 0x81, 0, true, 1 << 20).is_none());
            assert!(validate(3, 0x81, MAX_ISO_PACKET as jint + 1, true, 1 << 20).is_none());
            assert!(validate(3, 0x81, MAX_BULK_PAYLOAD as jint + 1, false, 1 << 20).is_none());
            assert!(validate(3, 0x81, 512, false, MAX_FRAME_BYTES as jint + 1).is_none());
        }
    }
}
