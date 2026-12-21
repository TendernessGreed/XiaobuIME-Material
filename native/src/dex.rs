//! 每次只借用一份 DEX。索引仅保留命中特征的引用，跨 split 合并后再判定唯一性。
use alloc::vec::Vec;
type Result<T> = core::result::Result<T, ()>;
const EDITOR: &[u8] = b"Landroid/view/inputmethod/EditorInfo;";
const PARAM: &[u8] = b"Lcom/oplus/graphics/OplusBlurParam;";
const ROOT: &[u8] = b"Lcom/oplus/view/ViewRootManager;";
const MARKERS: &[&[u8]] = &[
    b"com.heytap.quicksearchbox",
    b"com.android.settings",
    b"com.android.contacts",
    b"com.coloros.filemanager",
    b"com.oplus.tips",
    b"com.heytap.market",
    b"mms_keyboard_material_adapted",
];
const GATE: &[u8] = b"(Landroid/view/inputmethod/EditorInfo;)Z";
const APPLY: &[u8] = b"(Landroid/view/inputmethod/EditorInfo;Z)V";
const FACTORY: &[u8] = b"()Lcom/oplus/graphics/OplusBlurParam;";
const EDGE: &[u8] = b"(Landroid/view/ViewGroup;ZFFFF)V";

#[derive(Clone, PartialEq, Eq)]
struct Member {
    owner: Vec<u8>,
    name: Vec<u8>,
    desc: Vec<u8>,
}

#[derive(Default)]
pub struct Index {
    gates: Vec<(Member, usize)>,
    sites: Vec<(Member, Member, bool)>,
    themes: Vec<Member>,
    checks: Vec<(Member, Vec<Member>)>,
    corners: Vec<(Member, Option<Member>)>,
    styles: Vec<Member>,
    factories: Vec<Member>,
    fields: Vec<Member>,
}

fn unique<T: PartialEq>(v: &mut Vec<T>, x: T) {
    if !v.contains(&x) {
        v.push(x)
    }
}
fn single<T>(mut it: impl Iterator<Item = T>) -> Option<T> {
    let first = it.next()?;
    it.next().is_none().then_some(first)
}

// 结果使用 DataInputStream 对应的大端计数和 DEX 原有的 MUTF-8 字节。
fn number(out: &mut Vec<u8>, v: usize) {
    out.extend_from_slice(&(v as u32).to_be_bytes());
}
fn put(out: &mut Vec<u8>, r: Option<&Member>) {
    out.push(r.is_some() as u8);
    if let Some(m) = r {
        for part in [&m.owner, &m.name, &m.desc] {
            out.extend_from_slice(&(part.len() as u16).to_be_bytes());
            out.extend_from_slice(part);
        }
    }
}

impl Index {
    pub fn finish(&self) -> Vec<u8> {
        let mut out = Vec::new();
        for n in [
            self.gates.len(),
            self.checks.len(),
            self.corners.len(),
            self.styles.len(),
            self.factories.len(),
        ] {
            number(&mut out, n)
        }
        put(&mut out, single(self.factories.iter()));
        number(&mut out, self.fields.len());
        for f in &self.fields {
            put(&mut out, Some(f))
        }
        let mut hit = None;
        for (gate, score) in &self.gates {
            let mut sites = Vec::new();
            let mut direct = false;
            for (target, site, blur) in &self.sites {
                if target == gate {
                    direct |= *blur;
                    unique(&mut sites, site)
                }
            }
            // 无日志时要求同一类具备应用、刷新两条调用路径，并命中至少三个名单标记。
            if !direct
                && !(*score >= 3
                    && sites.iter().any(|a| {
                        a.desc == APPLY
                            && sites
                                .iter()
                                .any(|b| a.owner == b.owner && b.desc == b"(ZZ)V")
                    }))
            {
                continue;
            }
            if hit.is_some() {
                put(&mut out, None);
                return out;
            }
            hit = Some((gate, sites));
        }
        let Some((gate, sites)) = hit else {
            put(&mut out, None);
            return out;
        };
        put(&mut out, Some(gate));
        let check = single(self.checks.iter().filter(|(reader, calls)| {
            self.themes
                .iter()
                .any(|t| t.owner == reader.owner && calls.contains(t))
        }));
        put(&mut out, check.map(|c| &c.0));
        number(&mut out, sites.len());
        for s in sites {
            put(&mut out, Some(s))
        }
        let corner = single(self.corners.iter());
        put(&mut out, corner.map(|c| &c.0));
        put(&mut out, corner.and_then(|c| c.1.as_ref()));
        put(
            &mut out,
            corner.and_then(|c| single(self.styles.iter().filter(|s| s.owner == c.0.owner))),
        );
        out
    }
}

struct Dex<'a> {
    data: &'a [u8],
    strings: usize,
    types: usize,
    protos: usize,
    fields: usize,
    methods: usize,
    sig: Vec<&'static [u8]>,
}

fn word(data: &[u8], p: usize) -> Result<usize> {
    Ok(u32::from_le_bytes(data.get(p..p + 4).ok_or(())?.try_into().map_err(|_| ())?) as usize)
}

impl<'a> Dex<'a> {
    fn byte(&self, p: usize) -> Result<u8> {
        self.data.get(p).copied().ok_or(())
    }
    fn half(&self, p: usize) -> Result<usize> {
        Ok(u16::from_le_bytes([self.byte(p)?, self.byte(p + 1)?]) as usize)
    }
    fn int(&self, p: usize) -> Result<usize> {
        word(self.data, p)
    }
    fn leb(&self, p: &mut usize) -> Result<usize> {
        let mut v = 0;
        for n in (0..=28).step_by(7) {
            let b = self.byte(*p)? as usize;
            *p += 1;
            if n == 28 && b > 15 {
                return Err(());
            }
            v |= (b & 127) << n;
            if b < 128 {
                return Ok(v);
            }
        }
        Err(())
    }
    fn string(&self, id: usize) -> Result<&'a [u8]> {
        if id >= self.int(56)? {
            return Err(());
        }
        let mut p = self.int(self.strings + 4 * id)?;
        self.leb(&mut p)?;
        let tail = self.data.get(p..).ok_or(())?;
        let bytes = &tail[..tail.len().min(256)];
        let end = bytes.iter().position(|&b| b == 0).unwrap_or(bytes.len());
        Ok(&bytes[..end])
    }
    fn ty(&self, id: usize) -> Result<&'a [u8]> {
        if id >= self.int(64)? {
            return Err(());
        }
        self.string(self.int(self.types + 4 * id)?)
    }
    fn method(&self, id: usize) -> Result<usize> {
        if id >= self.int(88)? {
            return Err(());
        }
        Ok(self.methods + 8 * id)
    }
    fn signature(&self, m: usize) -> Result<&'static [u8]> {
        self.sig.get(self.half(m + 2)?).copied().ok_or(())
    }
    fn member(&self, p: usize, desc: &[u8]) -> Result<Member> {
        let owner = self.ty(self.half(p)?)?;
        let name = self.string(self.int(p + 4)?)?;
        if !owner.starts_with(b"L")
            || !owner.ends_with(b";")
            || owner.len() < 3
            || name.is_empty()
            || name.len() == 256
        {
            return Err(());
        }
        Ok(Member {
            owner: owner.to_vec(),
            name: name.to_vec(),
            desc: desc.to_vec(),
        })
    }
    fn proto(&self, p: usize) -> Result<&'static [u8]> {
        let ret = self.ty(self.int(p + 4)?)?;
        let off = self.int(p + 8)?;
        if ret == PARAM && off == 0 {
            return Ok(FACTORY);
        }
        if ret != b"V" && ret != b"Z" {
            return Ok(b"");
        }
        let count = if off == 0 { 0 } else { self.int(off)? };
        let arg = |n: usize| self.ty(self.half(off + 4 + 2 * n)?);
        Ok(match count {
            0 if ret == b"V" => b"()V",
            0 => b"()Z",
            1 if arg(0)? == EDITOR && ret == b"Z" => GATE,
            1 if arg(0)? == EDITOR => b"(Landroid/view/inputmethod/EditorInfo;)V",
            2 if ret == b"V" && arg(1)? == b"Z" && arg(0)? == EDITOR => APPLY,
            2 if ret == b"V" && arg(1)? == b"Z" && arg(0)? == b"Z" => b"(ZZ)V",
            6 if ret == b"V"
                && arg(0)? == b"Landroid/view/ViewGroup;"
                && arg(1)? == b"Z"
                && arg(2)? == b"F"
                && arg(3)? == b"F"
                && arg(4)? == b"F"
                && arg(5)? == b"F" =>
            {
                EDGE
            }
            _ => b"",
        })
    }
    // 指令以 16 位代码单元计长，跳过 switch 和数组载荷。
    fn width(&self, p: usize, op: u8) -> Result<usize> {
        Ok(match op {
            0 => match self.byte(p + 1)? {
                1 => 4 + 2 * self.half(p + 2)?,
                2 => 2 + 4 * self.half(p + 2)?,
                3 => 4 + (self.half(p + 2)? * self.int(p + 4)?).div_ceil(2),
                _ => 1,
            },
            0x18 => 5,
            0xfa | 0xfb => 4,
            3
            | 6
            | 9
            | 0x14
            | 0x17
            | 0x1b
            | 0x24..=0x26
            | 0x2a..=0x2c
            | 0x6e..=0x72
            | 0x74..=0x78
            | 0xfc
            | 0xfd => 3,
            2
            | 5
            | 8
            | 0x13..=0x1c
            | 0x1f
            | 0x20
            | 0x22
            | 0x23
            | 0x29
            | 0x2d..=0x3d
            | 0x44..=0x6d
            | 0x90..=0xaf
            | 0xd0..=0xe2
            | 0xfe..=0xff => 2,
            _ => 1,
        })
    }
    fn inspect(&self, idx: &mut Index, m: usize, code: usize, budget: &mut usize) -> Result<()> {
        let sig = self.signature(m)?;
        let gate = sig == GATE;
        let query = sig == b"()Z";
        let corner = sig == b"()V";
        let mut p = code + 16;
        let bytes = 2 * self.int(code + 12)?;
        let end = p + bytes;
        if end > self.data.len() || bytes > *budget {
            return Err(());
        }
        *budget -= bytes;
        let (mut root, mut keyboard, mut params, mut radius, mut drawable) =
            (false, false, false, false, false);
        let (mut pkg, mut blur, mut key, mut mode, mut flag, mut value) =
            (false, false, false, false, false, false);
        let (mut log_a, mut log_b, mut score, mut edge) = (false, false, 0, None);
        let mut calls = Vec::new();
        let mut fields = Vec::new();
        while p < end {
            let op = self.byte(p)?;
            let next = p + 2 * self.width(p, op)?;
            if next > end {
                return Err(());
            }
            match op {
                0x1a | 0x1b if !corner => {
                    let s = self.string(if op == 0x1a {
                        self.half(p + 2)?
                    } else {
                        self.int(p + 2)?
                    })?;
                    if s == b"bgKeyboardBlur" && sig == FACTORY {
                        unique(&mut idx.factories, self.member(m, sig)?)
                    }
                    if gate && MARKERS.contains(&s) {
                        score += 1
                    }
                    for marker in [
                        b"applyBlurEnable".as_slice(),
                        b"set blurAppEnable",
                        b"blur UI refresh",
                    ] {
                        blur |= s.windows(marker.len()).any(|w| w == marker)
                    }
                    log_a |= s == b"applyBlurEnable pkg=";
                    log_b |= s == b" blurApp=";
                    key |= s == b"key_day_night_mode";
                    mode |= s == b"MODE_FOLLOW_SYS";
                }
                0x54 if gate => {
                    let f = self.field(p)?;
                    pkg |= self.ty(self.half(f)?)? == EDITOR
                        && self.string(self.int(f + 4)?)? == b"packageName";
                }
                0x62 if sig == APPLY => {
                    let f = self.field(p)?;
                    unique(&mut fields, self.member(f, self.ty(self.half(f + 2)?)?)?);
                }
                0x63 if query => flag = true,
                0x6e..=0x72 | 0x74..=0x78 => {
                    let target = self.method(self.half(p + 2)?)?;
                    let desc = self.signature(target)?;
                    if corner {
                        if op == 0x76
                            && self.byte(p + 1)? == 7
                            && desc == EDGE
                            && self.string(self.int(target + 4)?)? == b"<init>"
                        {
                            edge = Some(self.member(target, desc)?)
                        }
                        if op == 0x6e || op == 0x74 {
                            let name = self.string(self.int(target + 4)?)?;
                            if self.ty(self.half(target)?)? == ROOT {
                                params |= name == b"setBlurParams";
                                radius |= name == b"setBlurRadius";
                                drawable |= name == b"getBackgroundBlurDrawable";
                                root |= name == b"setCornerRadius";
                            }
                            keyboard |= name == b"getKbBackgroundView"
                                || name.starts_with(b"getBlurDelegateKbLayout");
                        }
                    } else {
                        if query {
                            value |= self.string(self.int(target + 4)?)? == b"getValue"
                        }
                        if desc == if query { b"()Z" } else { GATE } {
                            unique(&mut calls, self.member(target, desc)?)
                        }
                    }
                }
                _ => {}
            }
            if fields.len() + calls.len() > 512 {
                return Err(());
            }
            p = next;
        }
        if corner {
            if params && radius && drawable {
                unique(&mut idx.styles, self.member(m, sig)?)
            }
            if root && keyboard {
                unique(&mut idx.corners, (self.member(m, sig)?, edge))
            }
        } else if gate && pkg {
            unique(&mut idx.gates, (self.member(m, sig)?, score))
        } else if query {
            if key && mode {
                unique(&mut idx.themes, self.member(m, sig)?)
            }
            if flag && value && !calls.is_empty() {
                unique(&mut idx.checks, (self.member(m, sig)?, calls))
            }
        } else if !gate {
            if sig == APPLY && log_a && log_b {
                for f in fields {
                    unique(&mut idx.fields, f)
                }
            }
            for c in calls {
                unique(&mut idx.sites, (c, self.member(m, sig)?, blur))
            }
        }
        if idx.gates.len()
            + idx.sites.len()
            + idx.themes.len()
            + idx.checks.len()
            + idx.styles.len()
            + idx.corners.len()
            + idx.fields.len()
            + idx.factories.len()
            > 4096
        {
            return Err(());
        }
        Ok(())
    }
    fn field(&self, p: usize) -> Result<usize> {
        let id = self.half(p + 2)?;
        if id >= self.int(80)? {
            return Err(());
        }
        Ok(self.fields + 8 * id)
    }
}

pub fn scan(data: &[u8], idx: &mut Index) -> Result<()> {
    if !(112..=40 * 1024 * 1024).contains(&data.len())
        || !data.starts_with(b"dex\n")
        || word(data, 36)? != 112
        || word(data, 32)? != data.len()
    {
        return Err(());
    }
    for (p, width) in [(56, 4), (64, 4), (72, 12), (80, 8), (88, 8), (96, 32)] {
        let n = word(data, p)?;
        if (p != 56 && n > 65536) || word(data, p + 4)? + width * n > data.len() {
            return Err(());
        }
    }
    let mut d = Dex {
        data,
        strings: word(data, 60)?,
        types: word(data, 68)?,
        protos: word(data, 76)?,
        fields: word(data, 84)?,
        methods: word(data, 92)?,
        sig: Vec::new(),
    };
    for i in 0..d.int(72)? {
        d.sig.push(d.proto(d.protos + 12 * i)?)
    }
    let mut budget = data.len() * 2;
    for i in 0..d.int(96)? {
        let mut p = d.int(d.int(100)? + 32 * i + 24)?;
        if p == 0 {
            continue;
        }
        let fields = d.leb(&mut p)? + d.leb(&mut p)?;
        let direct = d.leb(&mut p)?;
        let virtuals = d.leb(&mut p)?;
        if fields > d.int(80)?
            || direct + virtuals > d.int(88)?
            || fields + direct + virtuals > budget
        {
            return Err(());
        }
        budget -= fields + direct + virtuals;
        for _ in 0..fields {
            d.leb(&mut p)?;
            d.leb(&mut p)?;
        }
        for count in [direct, virtuals] {
            let mut id = 0;
            for _ in 0..count {
                id += d.leb(&mut p)?;
                let access = d.leb(&mut p)?;
                let code = d.leb(&mut p)?;
                if code == 0 {
                    continue;
                }
                let m = d.method(id)?;
                let sig = d.signature(m)?;
                if sig.is_empty()
                    || sig == EDGE
                    || (sig == b"()Z" && access & 8 == 0)
                    || (sig == b"()V" && access & 8 != 0)
                {
                    continue;
                }
                d.inspect(idx, m, code, &mut budget)?;
            }
        }
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn rejects_truncated_tables() {
        let mut data = [0; 112];
        data[..4].copy_from_slice(b"dex\n");
        data[32] = 112;
        data[36] = 112;
        for i in 0..112 {
            assert!(scan(&data[..i], &mut Index::default()).is_err())
        }
        assert!(scan(&data, &mut Index::default()).is_ok());
        for pos in [56, 64, 72, 80, 88, 96] {
            data[pos] = 1;
            data[pos + 4] = 112;
            assert!(scan(&data, &mut Index::default()).is_err());
            data[pos] = 0;
        }
    }
}
