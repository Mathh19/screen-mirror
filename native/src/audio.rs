//! Bounded PCM ring for USB Audio Class (UAC1) capture. Pure logic, untrusted input (S-02).
//!
//! Every push and pop moves whole frames (16-bit stereo = 4 bytes). Keeping that alignment matters:
//! a 2-byte slip swaps left/right and puts them out of phase (the MS2109 issue Linux works around).

use std::collections::VecDeque;

/// One 16-bit stereo frame.
pub const FRAME: usize = 4;
/// 250 ms of 48 kHz stereo 16-bit. Older audio is dropped to keep latency low.
pub const RING_MAX: usize = 48_000 * FRAME / 4;

pub struct PcmRing {
    data: VecDeque<u8>,
    cap: usize,
}

impl PcmRing {
    pub fn new(cap: usize) -> Self {
        let cap = (cap - cap % FRAME).max(FRAME);
        Self { data: VecDeque::with_capacity(cap), cap }
    }

    pub fn len(&self) -> usize {
        self.data.len()
    }

    pub fn is_empty(&self) -> bool {
        self.data.is_empty()
    }

    /// Appends the whole frames of one iso packet; drops the oldest frames beyond capacity.
    pub fn push(&mut self, packet: &[u8]) {
        let usable = &packet[..packet.len() - packet.len() % FRAME];
        self.data.extend(usable);
        if self.data.len() > self.cap {
            let excess = self.data.len() - self.cap; // multiple of FRAME: both sides are
            self.data.drain(..excess);
        }
    }

    /// Moves as many whole frames as fit into `out`; returns bytes written.
    pub fn pop_into(&mut self, out: &mut [u8]) -> usize {
        let n = out.len().min(self.data.len());
        let n = n - n % FRAME;
        for (dst, src) in out.iter_mut().zip(self.data.drain(..n)) {
            *dst = src;
        }
        n
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn keeps_frame_alignment_on_odd_packets() {
        let mut r = PcmRing::new(64);
        r.push(&[1, 2, 3, 4, 5, 6]); // trailing half frame dropped
        assert_eq!(r.len(), 4);
        let mut out = [0u8; 7];
        assert_eq!(r.pop_into(&mut out), 4);
        assert_eq!(&out[..4], &[1, 2, 3, 4]);
        assert!(r.is_empty());
    }

    #[test]
    fn drops_oldest_when_full() {
        let mut r = PcmRing::new(8);
        r.push(&[1, 1, 1, 1, 2, 2, 2, 2]);
        r.push(&[3, 3, 3, 3]);
        let mut out = [0u8; 8];
        assert_eq!(r.pop_into(&mut out), 8);
        assert_eq!(out, [2, 2, 2, 2, 3, 3, 3, 3]);
    }

    #[test]
    fn pop_never_splits_a_frame() {
        let mut r = PcmRing::new(64);
        r.push(&[9; 12]);
        let mut out = [0u8; 6];
        assert_eq!(r.pop_into(&mut out), 4);
        assert_eq!(r.len(), 8);
    }

    #[test]
    fn capacity_is_frame_aligned_and_nonzero() {
        assert_eq!(PcmRing::new(0).cap, FRAME);
        assert_eq!(PcmRing::new(10).cap, 8);
    }
}
