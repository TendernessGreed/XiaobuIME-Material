use jni_sys::{jclass, jintArray, JNIEnv};

// 前 13 项为当前会话与两组样式选择，随后是 5 个场景半径及统一、亮、暗三套参数。
const N: usize = 13;
const LEN: usize = 18 + 3 * N;
fn resolve(v: &mut [i32; LEN]) {
    let [mode, night, key_mode, custom, third, smart, action, multi, chat, preview, keys, _, _] =
        <[i32; 13]>::try_from(&v[..13]).unwrap();
    let offset = |selection| {
        18 + if selection == 0 {
            0
        } else if night == 1 {
            2 * N
        } else {
            N
        }
    };
    let scene = if third == 0 {
        4
    } else if preview != 0 || action == 3 {
        0
    } else if chat != 0 || action == 4 {
        2
    } else if multi != 0 {
        1
    } else {
        3
    };
    let radius = if smart != 0 {
        v[13 + scene]
    } else if third != 0 {
        0
    } else {
        -1
    };
    // 键盘与按键独立开关、独立切换统一或分色方案。旧的分类配色统一继承主键颜色。
    v.copy_within(offset(mode)..offset(mode) + 3, 0);
    v.copy_within(offset(key_mode) + 3..offset(key_mode) + N, 3);
    if custom == 0 {
        v[..3].fill(-1);
    }
    if keys != 1 {
        v[3..N].fill(-1);
    }
    let ink = v[9];
    v[10..N].fill(ink);
    // 旧版按下反馈槽位保留在序列中，始终交给宿主绘制。
    v[4] = -1;
    let limits = [
        0xffffff, 100, 300, 100, 100, 20, 10, 12, 110, 0xffffff, 0xffffff, 0xffffff, 0xffffff,
    ];
    for (i, max) in limits.iter().enumerate() {
        if v[i] < 0 || v[i] > *max || (i == 8 && v[i] < 80) {
            v[i] = -1;
        }
    }
    if v[3] >= 0 {
        v[3] = (v[3] * 255 + 50) / 100;
    }
    // 间距相对宿主默认外观调整，使用千分比缩放，触控矩形保持原值。
    v[15] = if v[8] < 0 { 1000 } else { v[8] * 10 };
    v[16] = if v[6] < 0 { 0 } else { v[6] - 4 };
    v[17] = if v[7] < 0 { 0 } else { v[7] - 5 };
    v[13] = if !(0..=32).contains(&radius) {
        -1
    } else {
        radius
    };
    v[14] = 1;
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_xiaobuIME_material_NativeCore_resolve(
    env: *mut JNIEnv,
    _: jclass,
    arr: jintArray,
) {
    let j = &(**env).v1_2;
    if arr.is_null() || (j.GetArrayLength)(env, arr) != LEN as i32 {
        return;
    }
    let mut values = [-1; LEN];
    (j.GetIntArrayRegion)(env, arr, 0, LEN as i32, values.as_mut_ptr());
    if (j.ExceptionCheck)(env) {
        return;
    }
    resolve(&mut values);
    (j.SetIntArrayRegion)(env, arr, 0, 18, values.as_ptr());
}

#[test]
fn rules() {
    let mut v = [-1; LEN];
    v[..18].copy_from_slice(&[1, 1, 1, 1, 1, 1, 0, 1, 0, 0, 1, -1, 0, -1, 12, 4, 0, 24]);
    v[18 + 2 * N + 1] = 38;
    v[18 + N + 1] = 75;
    v[18 + 2 * N + 3] = 50;
    let run = |mut a: [i32; LEN]| {
        resolve(&mut a);
        a
    };
    assert_eq!((run(v)[1], run(v)[13], run(v)[3]), (38, 12, 128));
    v[1] = 0;
    assert_eq!(run(v)[1], 75);
    v[8] = 1;
    assert_eq!(run(v)[13], 4);
    v[4] = 0;
    assert_eq!(run(v)[13], 24);
    v[2] = 0;
    v[18 + 3] = 40;
    v[18 + 4] = 95;
    assert_eq!(run(v)[4], -1);
    v[18 + 9] = 0x123456;
    assert_eq!((run(v)[1], run(v)[3]), (75, 102));
    assert_eq!(&run(v)[9..13], &[0x123456; 4]);
    v[3] = 0;
    assert_eq!((run(v)[1], run(v)[3]), (-1, 102));
    v[3] = 1;
    v[10] = 0;
    assert_eq!(run(v)[1], 75);
    assert_eq!(&run(v)[3..13], &[-1; 10]);
    assert_eq!(run(v)[13], 24);
}
