package com.flamex111.dotly;

/** All geometry uses physical screen pixels. No view-relative insets. */
public final class IslandPolicy {
    public static final class Frame {
        public final int x, y, width, height, gapStart, gapEnd;
        public Frame(int x,int y,int w,int h,int a,int b) {
            this.x=x; this.y=y; width=w; height=h; gapStart=a; gapEnd=b;
        }
    }
    private static int clamp(int n,int lo,int hi) { return Math.max(lo, Math.min(n,hi)); }

    public static Frame compact(int screen,float density,int bar,int cx,int cy,int cw,int ch,
                                int dx,int dy,int widthPercent,int heightDp,boolean below) {
        int margin=Math.round(5*density);
        int safe=Math.max(bar,cy+(ch+1)/2);
        int gap=below?0: cw+Math.round(5*density);
        int h=Math.max(Math.round(heightDp*density),below?0:ch+Math.round(3*density));
        int wing=Math.round(32*density);
        int w=Math.min(screen-2*margin,Math.max(gap+2*wing,
            Math.round((below?104:96)*density*widthPercent/100f)));
        int x=clamp(cx-w/2+dx,margin,screen-margin-w);
        int y=below?Math.max(safe,safe+margin+dy):Math.max(0,cy-h/2+dy);
        int a=below?0:clamp(cx-x-gap/2,0,w);
        int b=below?0:clamp(cx-x+(gap+1)/2,0,w);
        return new Frame(x,y,w,h,a,b);
    }

    // Only a genuinely new event can interrupt a selected activity.
    public static int rank(String kind,boolean selected,boolean alert,int priority) {
        if ("call".equals(kind)) return 1000;
        if ("alarm".equals(kind)) return 950;
        if (selected) return 900;
        if (alert) return 800;
        return priority;
    }
    public static boolean alive(long now,long until,boolean pinned) {
        return pinned || until==0 || now<until;
    }
}
