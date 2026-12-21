package com.xiaobuIME.material;

public final class FinderTest {
    public static void main(String[] args) throws Exception {
        if (args.length==2 && args[1].equals("invalid")) {
            try { MaterialFinder.find(args[0]); }
            catch (java.io.IOException expected) { return; }
            throw new AssertionError("应拒绝损坏的 DEX");
        }
        StringBuilder report=new StringBuilder();
        MaterialFinder.Match hit = MaterialFinder.findWithReport(report,args[0]);
        if (args.length==4 && args[3].equals("full")) {
            if (hit==null || hit.allowlists.stream().noneMatch(f -> f.name.equals("list"))
                    || hit.style==null || !"style".equals(hit.style.name)
                    || hit.corners==null || !"corners".equals(hit.corners.name)
                    || hit.edge==null || !"demo.skins.Edge".equals(hit.edge.owner)
                    || hit.check==null || !"read".equals(hit.check.name))
                throw new AssertionError(report.toString());
            System.out.println(report);
        }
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
