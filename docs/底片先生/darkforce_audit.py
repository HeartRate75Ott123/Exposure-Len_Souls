"""Run from the mod root with Java 21 and Python + moderngl, numpy, Pillow.
Compiles the production mesh emitter, validates the GLSL interface and renders actual quads offscreen.
GPU timings are for the isolated draw only; they exclude Minecraft and driver startup.
"""
from pathlib import Path
import json
import subprocess
import re
import sys

import moderngl as gl
import numpy as np
from PIL import Image

out = Path("build/darkforce-audit")
out.mkdir(exist_ok=True, parents=True)
src = Path("src/main/java/com/plumejade/lensouls/negative/client/DarkforceMesh.java")
probe = out / "Emit.java"
probe.write_text("""
import com.plumejade.lensouls.negative.client.DarkforceMesh;
import java.nio.*;
import static com.plumejade.lensouls.negative.DarkforceLayout.*;
public class Emit {
    public static void main(String[] args) {
        verifyShell();
        ByteBuffer b = ByteBuffer.allocate(2 << 20).order(ByteOrder.LITTLE_ENDIAN);
        new DarkforceMesh((x,y,z,u,v,k,i,l,s) -> b.putFloat(x).putFloat(y).putFloat(z)
            .putFloat(u).putFloat(v).put((byte)k).put((byte)i).put((byte)l).put((byte)s)).emit();
        System.out.write(b.array(),0,b.position());
        System.out.flush();
    }
    static void verifyShell() {
        var cells = new boolean[48][21][64];
        shell((x,h,z) -> {
            if (cells[x+23][h][z+23]) throw new AssertionError("duplicate");
            cells[x+23][h][z+23]=true;
        });
        for(int z=-22;z<=37;z++) for(int x=-22;x<=22;x++) {
            if (!footprint(x,z)) continue;
            if (!cells[x+23][20][z+23]) throw new AssertionError("ceiling");
            for (int h=0;h<20;h++) {
                if (cells[x+23][h][z+23] != (z==23 && !door(x,h,z))) throw new AssertionError("throat");
                for(int[] d:new int[][]{{0,1},{0,-1},{1,0},{-1,0}}) {
                    int xx=x+d[0],zz=z+d[1];
                    if(!footprint(xx,zz) && !cells[xx+23][h][zz+23]) throw new AssertionError("leak");
                }
            }
        }
    }
}""", encoding="utf8")
layout = src.parent.parent/"DarkforceLayout.java"
subprocess.run(["javac", "-encoding", "UTF-8", "-d", str(out), str(layout), str(src), str(probe)], check=True)
data = subprocess.check_output(["java", "-cp", str(out), "Emit"])
quads = np.frombuffer(data, dtype=[("p","<f4",3), ("uv","<f4",2), ("color","u1",4)]).reshape(-1,4)
color, uv, p = quads["color"], quads["uv"], quads["p"]
assert np.isfinite(p).all() and np.isfinite(uv).all()
assert (color == color[:,:1]).all()
kind = color[:,0,0]
assert set(kind) == set(range(8))
assert np.all(uv[kind==5] == [[0,0],[1,0],[1,1],[0,1]])
for quad in p[kind!=5]:
    assert np.linalg.norm(np.cross(quad[1]-quad[0], quad[3]-quad[0]))>0
    assert np.allclose(quad[0]+quad[2],quad[1]+quad[3], atol=.00001)
assert (p[kind==1,:,1] == 0).all()
assert (p[kind==1, :,0].min(1) == [-22.5,-2.5,-8.5]).all()
assert (p[kind==1, :,2].max(1) == [22.5,26.5,37.5]).all()
print(len(quads), "quads,", len(data), "vertex bytes", np.bincount(kind))
sh = Path("src/main/resources/assets/lensouls/shaders/core/darkforce_scene")
vs, fs, meta = [sh.with_suffix(s).read_text(encoding="utf8") for s in [".vsh",".fsh",".json"]]
meta = json.loads(meta)
assert not re.search(r"\b(noise[1-4]|sample|filter|input|output|smooth|half|fixed|common|active|packed)\b", vs+fs)
ctx = gl.create_standalone_context(require=330)
print(ctx.info["GL_RENDERER"])
program = ctx.program(vertex_shader=vs, fragment_shader=fs)
assert set(program) == set(meta["attributes"]) | {u["name"] for u in meta["uniforms"]}
for u in meta["uniforms"]:
    assert program[u["name"]].dimension == u["count"] == len(u["values"])
ibo = (np.arange(len(quads),dtype="i4")[:,None]*4 + np.array([0,1,2,2,3,0],dtype="i4")).astype("u2")
vao = ctx.vertex_array(program, [(ctx.buffer(data), "3f 2f 4f1", "Position","UV0","Color")], ctx.buffer(ibo), index_element_size=2)
width, height = 1920,1080
fbo = ctx.simple_framebuffer((width,height), components=4)
fbo.use()
ctx.enable(gl.DEPTH_TEST)
ctx.depth_func = "<="
program["DfShadow"].value = (0,0,0)
program["DfTime"].value = 13.0

def render(name,eye,yaw,pitch,tick,closed=False,fov=70,bench=False,video=None):
    a,b = np.radians([yaw,pitch])
    forward = np.array([np.sin(a)*np.cos(b),np.sin(b),-np.cos(a)*np.cos(b)])
    right = np.array([np.cos(a),0,np.sin(a)])
    view = np.eye(4)
    view[:3,:3] = [right,np.cross(right,forward),-forward]
    f = 1/np.tan(np.radians(fov/2))
    near, far = .05, 768.
    proj = np.array([[f*height/width,0,0,0],[0,f,0,0],[0,0,-(far+near)/(far-near),-2*far*near/(far-near)],[0,0,-1,0]])
    program["DfView"].write((proj@view).T.astype("f4").tobytes())
    program["DfEye"].value = eye
    program["DfTick"].value = tick
    program["DfClosed"].value = float(closed)
    def draw():
        fbo.clear(1,0,1,1,depth=1)
        vao.render()
    draw()
    if video:
        video.write(fbo.read(components=3))
        return
    pixels = np.frombuffer(fbo.read(components=3),dtype=np.uint8).reshape(height,width,3)
    assert not np.any((pixels[:,:,0]==255)&(pixels[:,:,1]==0)), name+" uncovered"
    Image.fromarray(pixels[::-1]).save(out/(name+".png"))
    if bench and "--bench" in sys.argv:
        for i in range(100):
            draw()
        ctx.finish()
        results = []
        for i in range(120):
            q = ctx.query(time=True)
            program["DfTime"].value = 13+i/60
            fbo.clear(1,0,1,1,depth=1)
            with q:
                vao.render()
            results.append(q)
        ctx.finish()
        print(name, "GPU ms p50 p95 p99", np.percentile([q.elapsed/1e6 for q in results],[50,95,99]))
        program["DfTime"].value = 13.0
    assert ctx.error=="GL_NO_ERROR"

# Evaluate the real vertex motion across the transfer and animation cycle. The expanded
# bounds include an extra margin for long quads and the width of player bodies.
capture = ctx.program(vertex_shader=vs, varyings=["dfRay"])
batch = ctx.vertex_array(capture, [(ctx.buffer(data), "3f 2f 4f1", "Position","UV0","Color")])
buf = ctx.buffer(reserve=len(quads)*4*3*4)
capture["DfEye"].value = (0,0,0)
mask = np.isin(kind,[2,5,6,7])
for i in range(180):
    capture["DfTick"].value = float(min(76, i))
    capture["DfTime"].value = i*1.73
    batch.transform(buf, mode=gl.POINTS)
    pos = np.frombuffer(buf.read(),dtype="f4").reshape(-1,4,3)
    assert np.isfinite(pos).all()
    x,y,z = pos.transpose(2,0,1)
    occupied = (y>=-0.2)&(y<20.5)&mask[:,None]
    overlap = occupied & (((abs(x)<22.8)&(abs(z)<22.8)) | ((abs(x)<8.8)&(z>22.5)&(z<37.8)))
    if overlap.any():
        j,k = np.argwhere(overlap)[0]
        raise AssertionError((i,color[j,k],pos[j,k]))
print("180 motion samples cleared")
for t in [0,14,28,44,60,76]:
    render("phase%02d"%t,(-12,1.62,-14),145,-5,t,True,70,t in [0,44,76])
render("spawn",(0,1.62,8),0,-3,76,True,70,True)
render("entry",(0,1.62,32),0,0,0)
render("corner",(21,1.62,21),-45,7,76,True,70,True)
render("lens",(0,1.62,12),-26,12,76,True,32)
render("gate",(1.05,1.62,21.5),170,34,0)
render("ceiling",(-1,19,0),20,85,76)
render("ground",(2,2,-1),-32,-74,76)
print("GLSL interface, coverage, mesh and UV checks passed")
if "--video" in sys.argv:
    with subprocess.Popen(["ffmpeg","-v","error","-y","-f","rawvideo","-pix_fmt","rgb24",
                           "-s","1920x1080","-r","30","-i","-","-vf","vflip","-an",
                           "-c:v","libx264","-preset","veryfast","-crf","15","-pix_fmt","yuv420p",
                           "-movflags","+faststart",str(out/"transition.mp4")],stdin=subprocess.PIPE) as enc:
        for frame in range(240):
            t = frame/30
            program["DfTime"].value = 9+t
            render("",(-12,1.62,-14),145,-5,max(0,min(76,(t-1.5)*20)),True,video=enc.stdin)
        enc.stdin.close()
        assert enc.wait()==0
