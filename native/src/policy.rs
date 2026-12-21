use jni_sys::{jclass, jfloatArray, JNIEnv};

#[no_mangle]
pub extern "system" fn Java_com_xiaobuIME_material_NativeCore_admission(
    _: *mut JNIEnv,
    _: jclass,
    enabled: bool,
    denied: bool,
    valid: bool,
) -> i32 {
    if enabled && denied && valid {
        2
    } else {
        1
    }
}

fn radius(enabled: bool, smart: bool, third: bool, preview: bool, action: i32, multi: bool) -> i32 {
    if !enabled || !third {
        return -1;
    }
    if !smart {
        return 0;
    }
    if preview || action == 3 {
        -1
    } else if action != 4 && multi {
        12
    } else {
        0
    }
}

#[no_mangle]
pub extern "system" fn Java_com_xiaobuIME_material_NativeCore_corners(
    _: *mut JNIEnv,
    _: jclass,
    enabled: bool,
    smart: bool,
    third: bool,
    preview: bool,
    action: i32,
    multi: bool,
) -> i32 {
    radius(enabled, smart, third, preview, action, multi)
}

fn tint(color: &mut [f32; 4], rgb: i32, alpha: i32) {
    if rgb >= 0 {
        for (c, shift) in color.iter_mut().zip([16, 8, 0]) {
            *c = ((rgb >> shift) & 255) as f32 / 255.0;
        }
    }
    if alpha >= 0 {
        color[3] = alpha as f32 / 100.0
    }
}

// Java 传入独立副本，不改写输入法持有的数组。
#[no_mangle]
pub unsafe extern "system" fn Java_com_xiaobuIME_material_NativeCore_tint(
    env: *mut JNIEnv,
    _: jclass,
    copy: jfloatArray,
    rgb: i32,
    alpha: i32,
) {
    let j = &(**env).v1_2;
    if copy.is_null() || (j.GetArrayLength)(env, copy) != 4 {
        return;
    }
    let mut color = [0.0; 4];
    (j.GetFloatArrayRegion)(env, copy, 0, 4, color.as_mut_ptr());
    if (j.ExceptionCheck)(env) {
        return;
    }
    tint(&mut color, rgb, alpha);
    (j.SetFloatArrayRegion)(env, copy, 0, 4, color.as_ptr());
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn preserves_native_channels() {
        let mut color = [0.1, 0.2, 0.3, 0.4];
        tint(&mut color, -1, 50);
        assert_eq!(color, [0.1, 0.2, 0.3, 0.5]);
        tint(&mut color, 0xff0080, -1);
        assert_eq!(color, [1.0, 0.0, 128.0 / 255.0, 0.5]);
    }
    #[test]
    fn preview_is_independent_of_action() {
        for action in 0..8 {
            assert_eq!(radius(true, true, true, true, action, true), -1);
            assert_eq!(radius(true, false, true, true, action, true), 0);
        }
    }
}
