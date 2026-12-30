package com.xiaobuIME.material;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Arrays;

// 与 native/src/styles.rs 共享顺序。-1 表示沿用输入法当前值。
final class StyleRules {
    static final int RGB=0, ALPHA=1, BLUR=2, KEY=3, PRESS=4, RADIUS=5, X=6, Y=7,
            SIZE=8, TEXT=9, DIGIT=10, SYMBOL=11, FUNCTION=12, COUNT=13;
    static final int[] DEFAULT_CORNERS={-1,12,0,0,-1};
    static JSONObject parse(String raw) {
        try {return new JSONObject(raw);}
        catch (Exception bad) {return new JSONObject();}
    }
    final JSONObject root;
    final String source;
    StyleRules(String raw) {
        source=raw;
        root=parse(raw);
    }
    int[] resolve(String pkg,boolean dark,boolean custom,boolean third,boolean smart,int action,
                  boolean multi,boolean chat,int rgb,int alpha,int blur) {
        int[] v=new int[18+COUNT*3];
        Arrays.fill(v,-1);
        v[0]=root.optInt("mode",0);
        v[1]=dark?1:0;
        v[2]=root.optInt("keyMode",v[0]);
        v[10]=root.optBoolean("keysEnabled",custom)?1:0;
        v[3]=custom?1:0;
        v[4]=third?1:0;
        v[5]=smart?1:0;
        v[6]=action;
        v[7]=multi?1:0;
        v[8]=chat?1:0;
        v[9]=Policy.MODULE.equals(pkg)?1:0;
        JSONArray radii=root.optJSONArray("r");
        for(int i=0;i<5;i++) v[13+i]=radii==null?DEFAULT_CORNERS[i]:radii.optInt(i,DEFAULT_CORNERS[i]);
        for(int i=0;i<3;i++) {
            JSONArray profile=root.optJSONArray("p"+i);
            int start=18+i*COUNT;
            v[start]=rgb;v[start+1]=alpha;v[start+2]=blur;
            if(profile!=null) for(int n=0;n<COUNT;n++) v[start+n]=profile.optInt(n,-1);
        }
        NativeCore.resolve(v);
        return v;
    }
}
