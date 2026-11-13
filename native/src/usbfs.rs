//! Minimal Linux usbfs URB queue (isochronous or bulk) on a file descriptor
//! obtained from Android's `UsbDeviceConnection`. All `unsafe` lives here (S-04).
//!
//! usbfs copies completed data into our buffers *during* the REAPURB ioctl, so the
//! one invariant to keep is: a submitted transfer's memory must outlive its reap.
//! `Pool::drop` enforces it (discard + reap, or leak if the kernel never returns them).

use std::io;
use std::mem::size_of;
use std::os::fd::RawFd;
use std::sync::atomic::{AtomicBool, Ordering};
use std::time::{Duration, Instant};

const URB_TYPE_ISO: u8 = 0;
const URB_TYPE_BULK: u8 = 3;
const URB_ISO_ASAP: u32 = 0x02;
pub const ISO_PACKETS_PER_URB: usize = 32;
const ISO_URBS: usize = 8;
const BULK_URBS: usize = 4;

#[repr(C)]
#[derive(Clone, Copy, Default)]
struct IsoPacketDesc {
    length: u32,
    actual_length: u32,
    status: u32,
}

/// Mirrors `struct usbdevfs_urb` (linux/usbdevice_fs.h); layout is ABI-correct on 32 and 64 bit.
#[repr(C)]
struct UrbHeader {
    typ: u8,
    endpoint: u8,
    status: i32,
    flags: u32,
    buffer: *mut libc::c_void,
    buffer_length: i32,
    actual_length: i32,
    start_frame: i32,
    number_of_packets: i32,
    error_count: i32,
    signr: u32,
    usercontext: *mut libc::c_void,
}

/// Header immediately followed by the iso descriptors, as the kernel expects.
#[repr(C)]
struct Urb {
    hdr: UrbHeader,
    iso: [IsoPacketDesc; ISO_PACKETS_PER_URB],
}

const fn ioc(dir: u32, nr: u32, size: usize) -> u32 {
    (dir << 30) | ((size as u32) << 16) | ((b'U' as u32) << 8) | nr
}
const SUBMITURB: u32 = ioc(2, 10, size_of::<UrbHeader>()); // _IOR
const DISCARDURB: u32 = ioc(0, 11, 0); // _IO
const REAPURBNDELAY: u32 = ioc(1, 13, size_of::<*mut libc::c_void>()); // _IOW

#[derive(Clone, Copy)]
pub struct Config {
    pub endpoint: u8,
    pub iso: bool,
    /// Iso: bytes per packet (wMaxPacketSize × mult). Bulk: dwMaxPayloadTransferSize.
    pub packet_size: usize,
    /// Iso packets per URB (1..=ISO_PACKETS_PER_URB): fewer = lower latency (audio), more = fewer syscalls (video).
    pub packets_per_urb: usize,
}

struct Transfer {
    urb: Urb,
    buf: Vec<u8>,
    in_flight: bool,
}

struct Pool {
    fd: RawFd,
    cfg: Config,
    transfers: Vec<Box<Transfer>>,
}

impl Pool {
    fn new(fd: RawFd, cfg: Config) -> Self {
        let (count, len) = if cfg.iso {
            (ISO_URBS, cfg.packet_size * cfg.packets_per_urb)
        } else {
            (BULK_URBS, cfg.packet_size)
        };
        let transfers = (0..count)
            .map(|_| {
                Box::new(Transfer {
                    // SAFETY: Urb is plain-old-data (ints + raw pointers); all-zero is valid.
                    urb: unsafe { std::mem::zeroed() },
                    buf: vec![0; len],
                    in_flight: false,
                })
            })
            .collect();
        Self { fd, cfg, transfers }
    }

    fn submit(&mut self, i: usize) -> io::Result<()> {
        let cfg = self.cfg;
        let t = &mut self.transfers[i];
        let packets = if cfg.iso { cfg.packets_per_urb } else { 0 };
        t.urb.hdr = UrbHeader {
            typ: if cfg.iso { URB_TYPE_ISO } else { URB_TYPE_BULK },
            endpoint: cfg.endpoint,
            status: 0,
            flags: if cfg.iso { URB_ISO_ASAP } else { 0 },
            buffer: t.buf.as_mut_ptr().cast(),
            buffer_length: t.buf.len() as i32, // bounded by validate() in lib.rs
            actual_length: 0,
            start_frame: 0,
            number_of_packets: packets as i32,
            error_count: 0,
            signr: 0,
            usercontext: std::ptr::null_mut(),
        };
        for d in &mut t.urb.iso[..packets] {
            *d = IsoPacketDesc { length: cfg.packet_size as u32, ..Default::default() };
        }
        // SAFETY: `t` is boxed (stable address) and owned by the pool; Drop guarantees it
        // outlives the kernel's use of it (reaped, or leaked).
        let r = unsafe { libc::ioctl(self.fd, SUBMITURB as _, &mut t.urb as *mut Urb) };
        if r < 0 {
            return Err(io::Error::last_os_error());
        }
        t.in_flight = true;
        Ok(())
    }

    /// Returns the index of a completed transfer, or None if nothing is ready.
    fn reap(&mut self) -> io::Result<Option<usize>> {
        let mut done: *mut Urb = std::ptr::null_mut();
        // SAFETY: the kernel writes one pointer into `done` and copies completion data into
        // buffers that are still alive (only reaped while the pool lives).
        let r = unsafe { libc::ioctl(self.fd, REAPURBNDELAY as _, &mut done as *mut *mut Urb) };
        if r < 0 {
            let e = io::Error::last_os_error();
            return if e.raw_os_error() == Some(libc::EAGAIN) { Ok(None) } else { Err(e) };
        }
        // Identify by address instead of dereferencing the returned pointer.
        let i = self.transfers.iter().position(|t| std::ptr::eq(&t.urb, done));
        if let Some(i) = i {
            self.transfers[i].in_flight = false;
        }
        Ok(i)
    }

    /// Calls `f` with each UVC payload contained in a completed transfer.
    fn payloads(&self, i: usize, f: &mut impl FnMut(&[u8])) {
        let t = &self.transfers[i];
        if self.cfg.iso {
            let ps = self.cfg.packet_size;
            for (n, d) in t.urb.iso.iter().take(self.cfg.packets_per_urb).enumerate() {
                let len = (d.actual_length as usize).min(ps);
                if d.status == 0 && len > 0 {
                    f(&t.buf[n * ps..n * ps + len]);
                }
            }
        } else if t.urb.hdr.status == 0 {
            let len = (t.urb.hdr.actual_length.max(0) as usize).min(t.buf.len());
            if len > 0 {
                f(&t.buf[..len]);
            }
        }
    }

    fn wait(&self, ms: i32) -> io::Result<()> {
        let mut p = libc::pollfd { fd: self.fd, events: libc::POLLOUT, revents: 0 };
        // SAFETY: single valid pollfd.
        let r = unsafe { libc::poll(&mut p, 1, ms) };
        if r < 0 {
            return Err(io::Error::last_os_error());
        }
        if p.revents & (libc::POLLERR | libc::POLLHUP) != 0 {
            return Err(io::Error::from_raw_os_error(libc::ENODEV));
        }
        Ok(())
    }
}

impl Drop for Pool {
    fn drop(&mut self) {
        for t in self.transfers.iter_mut().filter(|t| t.in_flight) {
            // SAFETY: DISCARDURB only identifies the URB by address; failure is harmless.
            unsafe { libc::ioctl(self.fd, DISCARDURB as _, &mut t.urb as *mut Urb) };
        }
        let deadline = Instant::now() + Duration::from_millis(500);
        while self.transfers.iter().any(|t| t.in_flight) && Instant::now() < deadline {
            match self.reap() {
                Ok(Some(_)) => {}
                Ok(None) => {
                    let _ = self.wait(20);
                }
                Err(_) => break, // device gone: the kernel killed every URB
            }
        }
        if self.transfers.iter().any(|t| t.in_flight) {
            // The kernel may still reap into these on a later ioctl on this fd: never free them.
            std::mem::forget(std::mem::take(&mut self.transfers));
        }
    }
}

/// Streams until `stop` is set or the device fails. Each UVC payload goes to `on_payload`.
pub fn stream(fd: RawFd, cfg: Config, stop: &AtomicBool, mut on_payload: impl FnMut(&[u8])) -> io::Result<()> {
    let mut pool = Pool::new(fd, cfg);
    for i in 0..pool.transfers.len() {
        pool.submit(i)?;
    }
    while !stop.load(Ordering::Relaxed) {
        pool.wait(100)?;
        while let Some(i) = pool.reap()? {
            pool.payloads(i, &mut on_payload);
            if !stop.load(Ordering::Relaxed) {
                pool.submit(i)?;
            }
        }
    }
    Ok(())
}
