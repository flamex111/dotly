package com.flamex111.dotly;

public final class IslandCheck {
    private static int checks;
    private static void check(boolean condition,String label) {
        if (!condition) throw new AssertionError(label);
        checks++;
    }
    public static void main(String[] args) {
        for(int width : new int[]{720,1080,1200,1440,1800}) {
            float scale = width / 400f;
            int bar=Math.round(44*scale), hole=Math.round(19*scale);
            for (int x : new int[]{Math.round(width*.06f),width/2,width-Math.round(width*.06f)}) {
                for (int percent : new int[]{85,100,148}) {
                    var f=IslandPolicy.compact(width,scale,bar,x,bar/2,hole,hole,0,0,percent,30,false);
                    check(f.x>=0 && f.x+f.width<=width,"off screen");
                    check(f.y<=bar/2-hole/2 && f.y+f.height>=bar/2+hole/2,"camera uncovered");
                    check(f.x+f.gapStart<=x-hole/2 && f.x+f.gapEnd>=x+hole/2,"camera blocked by content");
                    check(Math.max(f.width-f.gapEnd,f.gapStart)>=30*scale,"no usable wing");
                    if(x==width/2) check(Math.abs(f.x+f.width/2-x)<=1,"not centred");
                    var g=IslandPolicy.compact(width,scale,bar,x,bar/2,hole,hole,-95,-70,percent,30,true);
                    check(g.y>=bar && g.x>=0 && g.gapEnd==0,"floating mode overlap");
                }
            }
        }
        int music=IslandPolicy.rank("music",false,false,75);
        check(music>IslandPolicy.rank("system",false,false,5),"recorder covers WAVR");
        check(music>IslandPolicy.rank("notification",false,false,48),"old alert covers WAVR");
        check(music<IslandPolicy.rank("notification",false,true,48),"fresh alert invisible");
        check(IslandPolicy.rank("call",false,false,100)>IslandPolicy.rank("music",true,false,75),"call hidden");
        check(IslandPolicy.alive(100,0,false),"persistent activity expired");
        check(IslandPolicy.alive(100,80,true),"expanded alert disappeared");
        check(!IslandPolicy.alive(100,80,false),"collapsed alert stuck");
        System.out.println(checks+" checks passed");
    }
}
