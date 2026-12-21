//! JNI 仅在扫描线程借用输入数组。Java 负责读取 ZIP、关闭文件和处理异常。
use crate::dex;
use core::ptr::{null, null_mut};
use jni_sys::{jbyteArray, jclass, jobject, JNIEnv, JNI_ABORT};

#[no_mangle]
pub unsafe extern "system" fn Java_com_xiaobuIME_material_NativeCore_scan(
    env: *mut JNIEnv,
    _: jclass,
    source: jobject,
) -> jbyteArray {
    let j = &(**env).v1_2;
    let class = (j.GetObjectClass)(env, source);
    if class.is_null() {
        return null_mut();
    }
    let next = (j.GetMethodID)(env, class, c"nextDex".as_ptr(), c"()[B".as_ptr());
    if next.is_null() {
        return null_mut();
    }
    let mut index = dex::Index::default();
    loop {
        let arr = (j.CallObjectMethodA)(env, source, next, null());
        if (j.ExceptionCheck)(env) {
            return null_mut();
        }
        if arr.is_null() {
            break;
        }
        let n = (j.GetArrayLength)(env, arr);
        if !(112..=40 * 1024 * 1024).contains(&n) {
            return null_mut();
        }
        let p = (j.GetByteArrayElements)(env, arr, null_mut());
        if p.is_null() {
            return null_mut();
        }
        // 借用在 Release 前结束，索引只持有独立副本。不能在长时间扫描中锁住 GC。
        let result = dex::scan(
            core::slice::from_raw_parts(p.cast(), n as usize),
            &mut index,
        );
        (j.ReleaseByteArrayElements)(env, arr, p, JNI_ABORT);
        (j.DeleteLocalRef)(env, arr);
        if result.is_err() {
            return null_mut();
        }
    }
    let result = index.finish();
    let n = result.len() as i32;
    let out = (j.NewByteArray)(env, n);
    if !out.is_null() {
        (j.SetByteArrayRegion)(env, out, 0, n, result.as_ptr().cast())
    }
    out
}
