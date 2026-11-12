//! UVC payload → frame reassembly. Pure logic: every byte here comes from an
//! untrusted device, so all sizes are validated and memory is capped (S-02, S-03).

/// Hard cap regardless of what the device announces (S-02).
pub const MAX_FRAME_BYTES: usize = 16 * 1024 * 1024;

const FID: u8 = 0x01;
const EOF: u8 = 0x02;
const ERR: u8 = 0x40;

pub struct FrameAssembler {
    buf: Vec<u8>,
    max: usize,
    fid: Option<bool>,
    /// Discard data until the current frame ends. Starts true: the first frame
    /// is usually joined mid-way and would be corrupt.
    dropping: bool,
}

impl FrameAssembler {
    pub fn new(max_frame: usize) -> Self {
        Self { buf: Vec::new(), max: max_frame.min(MAX_FRAME_BYTES), fid: None, dropping: true }
    }

    /// Feeds one UVC payload (header + data). Calls `emit` for every complete frame.
    pub fn push(&mut self, payload: &[u8], emit: &mut impl FnMut(&[u8])) {
        let Some(&hlen) = payload.first() else { return };
        let hlen = hlen as usize;
        if hlen < 2 || hlen > payload.len() {
            return; // malformed header (S-03)
        }
        let info = payload[1];
        let fid = info & FID != 0;
        if self.fid.is_some_and(|f| f != fid) {
            self.finish(emit); // FID toggled: previous frame ended without EOF
        }
        self.fid = Some(fid);
        if info & ERR != 0 {
            self.dropping = true;
        }
        let data = &payload[hlen..];
        if !self.dropping {
            if self.buf.len() + data.len() > self.max {
                self.dropping = true; // oversized frame (S-02)
            } else {
                self.buf.extend_from_slice(data);
            }
        }
        if info & EOF != 0 {
            self.finish(emit);
        }
    }

    fn finish(&mut self, emit: &mut impl FnMut(&[u8])) {
        if !self.dropping && !self.buf.is_empty() {
            emit(&self.buf);
        }
        self.buf.clear();
        self.dropping = false;
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn pkt(info: u8, data: &[u8]) -> Vec<u8> {
        let mut p = vec![2, info];
        p.extend_from_slice(data);
        p
    }

    fn run(max: usize, packets: &[Vec<u8>]) -> Vec<Vec<u8>> {
        let mut a = FrameAssembler::new(max);
        let mut out = Vec::new();
        for p in packets {
            a.push(p, &mut |f| out.push(f.to_vec()));
        }
        out
    }

    #[test]
    fn first_partial_frame_is_dropped_then_frames_assemble_on_eof() {
        let frames = run(1024, &[
            pkt(0, b"tail"), pkt(EOF, b"!"),            // joined mid-frame: dropped
            pkt(FID, b"ab"), pkt(FID, b"cd"), pkt(FID | EOF, b"e"),
            pkt(0, b"xy"), pkt(EOF, b""),
        ]);
        assert_eq!(frames, vec![b"abcde".to_vec(), b"xy".to_vec()]);
    }

    #[test]
    fn fid_toggle_ends_frame_without_eof() {
        let frames = run(1024, &[pkt(0, b"x"), pkt(FID | EOF, b""), pkt(0, b"ab"), pkt(FID, b"cd")]);
        assert_eq!(frames, vec![b"ab".to_vec()]);
    }

    #[test]
    fn error_bit_drops_frame() {
        let frames = run(1024, &[pkt(EOF, b""), pkt(FID, b"ab"), pkt(FID | ERR, b"cd"), pkt(FID | EOF, b"")]);
        assert!(frames.is_empty());
    }

    #[test]
    fn oversized_frame_is_dropped_and_next_one_survives() {
        let frames = run(4, &[pkt(EOF, b""), pkt(FID, b"abc"), pkt(FID | EOF, b"de"), pkt(EOF, b"ok")]);
        assert_eq!(frames, vec![b"ok".to_vec()]);
    }

    #[test]
    fn malformed_headers_are_ignored() {
        let frames = run(1024, &[
            vec![], vec![0], vec![1, EOF], vec![9, EOF, 1], // empty, hlen<2, hlen>len
            pkt(EOF, b""), pkt(FID | EOF, b"ok"),
        ]);
        assert_eq!(frames, vec![b"ok".to_vec()]);
    }

    #[test]
    fn cap_never_exceeds_global_limit() {
        assert_eq!(FrameAssembler::new(usize::MAX).max, MAX_FRAME_BYTES);
    }
}
