package com.plumejade.lensouls.client.menu;

import static java.lang.Math.*;

/** Orthographic camera in local coordinates. Back-to-front surfaces share one triangle batch. */
public final class CameraModel {
    public interface Vertices { void add(float x, float y, int colour); }
    private static final int N = 56;
    private static final float[] COS = new float[N+1], SIN = new float[N+1];
    static {
        for (int i=0; i<=N; i++) {
            COS[i]=(float)cos(i*2*PI/N);
            SIN[i]=(float)sin(i*2*PI/N);
        }
    }
    private final Vertices out;
    private final float cy, sy, cp, sp, tilt, turn;

    public CameraModel(Vertices out, float yaw, float pitch) {
        this.out=out;
        cy=(float)cos(yaw); sy=(float)sin(yaw);
        cp=(float)cos(pitch); sp=(float)sin(pitch);
        tilt=pitch; turn=yaw;
    }
    private void v(float x,float y,float z,int c) {
        out.add(x*cy+z*sy, y*cp+(z*cy-x*sy)*sp,c | 0xff000000);
    }
    private static int mix(int a,int b,double t) {
        t=max(0,min(1,t));
        int r=(int)((a>>16&255)*(1-t)+(b>>16&255)*t);
        int g=(int)((a>>8&255)*(1-t)+(b>>8&255)*t);
        return r<<16|g<<8|(int)((a&255)*(1-t)+(b&255)*t);
    }
    private void face(float x,float y,float z,float w,float h,int top,int bottom) {
        v(x,y,z,top); v(x+w,y,z,top); v(x,y+h,z,bottom);
        v(x,y+h,z,bottom); v(x+w,y,z,top); v(x+w,y+h,z,bottom);
    }
    private void box(float x,float y,float w,float h,float back,float z,int top,int bottom) {
        float side=sy>0?x:x+w, edge=sp>0?y:y+h;
        int shadow=mix(bottom,0x102644,.36), light=sp>0?mix(top,0xe8ffff,.25):shadow;
        v(side,y,back,shadow);v(side,y+h,back,shadow);v(side,y,z,bottom);
        v(side,y,z,bottom);v(side,y+h,back,shadow);v(side,y+h,z,shadow);
        v(x,edge,back,light);v(x+w,edge,back,light);v(x,edge,z,light);
        v(x,edge,z,light);v(x+w,edge,back,light);v(x+w,edge,z,light);
        face(x,y,z,w,h,top,bottom);
    }
    private void disk(float x,float y,float z,float r,int centre,int rim) {
        for(int i=0;i<N;i++) {
            v(x,y,z,centre);
            v(x+r*COS[i],y+r*SIN[i],z,rim);
            v(x+r*COS[i+1],y+r*SIN[i+1],z,rim);
        }
    }
    private void ring(float r,float back,float z,int dark,int light) {
        for(int i=0;i<N;i++) {
            float x=7+r*COS[i], y=3+r*SIN[i], u=7+r*COS[i+1], b=3+r*SIN[i+1];
            int c=mix(dark,light, (.47-.45*SIN[i])*(i%2==0?.82:1));
            v(x,y,back,c);v(u,b,back,c);v(x,y,z,c);
            v(x,y,z,c);v(u,b,back,c);v(u,b,z,c);
        }
        disk(7,3,z,r,light,dark);
    }
    public void draw(float focus,float shutter) {
        box(-49,-27,98,58,-16,7,0x34506a,0x14213c);
        box(-49,26,98,4,-16,7,0xb9d4dc,0x637892);
        box(-49,-29,98,15,-16,7,0xf6f5e9,0x9fbcca);
        box(-47,-13,18,38,7,12,0x263f56,0x102137);
        box(25,-35,16,6,-10,1,0xdce9ee,0x51647d);
        box(-37,-34+shutter*2,11,5,-8,0,0xe7e8dc,0x728696);
        face(-16,-26,7,10,7,0x516177,0x273454);
        face(27,-27,7,16,10,0x192645,0x274762);
        face(29,-26,7,12,6,0x253558,0x9be7eb);
        disk(-22,13,8,3,0xfffefa,0x7d9dae);
        ring(27,7,10,0x6a7b8c,0xf4f6ed);
        ring(25,10,19,0x0d1a34,0x566f85);
        float z=25+focus*5-shutter*3;
        ring(23,19,z,0x263851,0xb7cbd0);
        disk(7,3,z,22,0x6d8fba,0x0a152d);
        disk(7,3,z,20,0x172041,0x9ac3d1);
        disk(7,3,z,19,0x347d99,0x122342);
        // Coating highlights move across the glass independently of the barrel.
        double angle=turn*3+tilt*2;
        for(int i=0;i<N;i++) {
            double a=2*PI*i/N+angle;
            int pigment=mix(0x63f4eb,0xa67bfd,.5+.5*cos(a*2));
            pigment=mix(pigment,0xffc582,pow(max(0,cos(a+1.1)),8));
            int c=mix(0x194574,pigment,.12+.76*pow(cos(a+.75),4));
            v(7,3,z,0x061734);
            v(7+17*COS[i],3+17*SIN[i],z,c);
            v(7+17*COS[i+1],3+17*SIN[i+1],z,c);
        }
        float opening=(11+focus*1.6f)*(1-.94f*shutter);
        for(int i=0;i<8;i++) {
            double a=i*PI/4+shutter*.75;
            v(7,3,z,0x040c20);
            v(7+opening*(float)cos(a),3+opening*(float)sin(a),z,0x102142);
            v(7+opening*(float)cos(a+PI/4),3+opening*(float)sin(a+PI/4),z,0x102142);
        }
        disk(2-turn*13,-4-tilt*12,z,3.6f,0xefffff,0x649fcb);
        disk(7-turn*11,-7-tilt*10,z,1.3f,0xffffff,0xc6fafa);
        disk(14+turn*8,10+tilt*8,z,1.7f,0xe7ceff,0x8777ee);
    }
}
