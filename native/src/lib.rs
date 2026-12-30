#![cfg_attr(target_os = "android", no_std)]

extern crate alloc;
mod bridge;
mod dex;
mod policy;
mod styles;

// Android 只链接 core、alloc 和系统 libc。桌面测试使用标准库及其测试运行器。
#[cfg(target_os = "android")]
mod android {
    use core::alloc::{GlobalAlloc, Layout};
    use core::ffi::c_void;

    #[link(name = "c")]
    extern "C" {
        fn posix_memalign(out: *mut *mut c_void, align: usize, size: usize) -> i32;
        fn free(ptr: *mut c_void);
        fn abort() -> !;
    }

    struct System;
    #[global_allocator]
    static HEAP: System = System;

    // 每次分配都遵守 Layout 对齐要求，失败时返回空指针。
    unsafe impl GlobalAlloc for System {
        unsafe fn alloc(&self, layout: Layout) -> *mut u8 {
            let mut p = core::ptr::null_mut();
            let align = layout.align().max(core::mem::size_of::<usize>());
            if posix_memalign(&mut p, align, layout.size()) != 0 {
                return core::ptr::null_mut();
            }
            p.cast()
        }
        unsafe fn dealloc(&self, p: *mut u8, _: Layout) {
            free(p.cast())
        }
    }

    #[panic_handler]
    fn panic(_: &core::panic::PanicInfo) -> ! {
        unsafe { abort() }
    }
}
