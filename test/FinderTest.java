package com.xiaobuIME.material;

public final class FinderTest {
    public static void main(String[] args) throws Exception {
        MaterialFinder.Match hit = MaterialFinder.find(args[0]);
        if (args.length==1) {
            if (hit!=null) throw new AssertionError("误识别");
            System.out.println("NO MATCH");
            return;
        }
        if (hit==null || !hit.gate.name.equals(args[1]) || !hit.gate.owner.equals(args[2])
            || hit.callers.size()!=2) throw new AssertionError("识别失败");
        System.out.println(hit.gate + " " + hit.callers + " " + hit.check);
        if (args.length==3) {
            System.out.println("原生名单候选 "+hit.allowlists);
            if (hit.allowlists.isEmpty()) throw new AssertionError("原生名单候选字段缺失");
            System.out.println("圆角 "+hit.corners+" 边缘 "+hit.edge);
            if (hit.style==null) throw new AssertionError("样式接口缺失");
            System.out.println("样式 "+hit.style);
            if (hit.corners==null || hit.edge==null) throw new AssertionError("圆角接口缺失");
        }
        if (args.length==3 && (hit.check==null || !hit.check.name.equals("b")))
            throw new AssertionError("状态方法缺失");
    }
}
