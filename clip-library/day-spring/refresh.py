"""Build the spring revision from the approved source set and the first review timeline."""
from pathlib import Path
from datetime import datetime
import hashlib, json, math, random, shutil, struct, subprocess, wave, uuid
import numpy as np
from PIL import Image, ImageDraw

root=Path(__file__).resolve().parents[2]
parent=next((root/"output").glob("spring-continuity-v001*/bundle.json"))
prior=json.loads(parent.read_text())
video=parent.parent/prior["video_path"]
slug="spring-refresh-v003"
d=root/"output"/(slug+"_"+datetime.now().strftime("%Y-%m-%d_%H-%M"))
d.mkdir()
work=d/"stems"
work.mkdir()
def sha(p):
    with p.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()
def run(*args):
    return subprocess.check_output([str(a) for a in args])
def save(name,obj): (d/name).write_text(json.dumps(obj,indent=2))
assert sha(video)==prior["sha256"]
soundfont=root/"assets/audio/soundfonts/FluidR3_GM.sf2"
breeze=root/"assets/audio/ambience/day-spring-morning/morning_breeze-ambience.m4a"
save("reuse-plan.json",dict(production_id=str(uuid.uuid4()),scene="day-spring",reuse=[str(parent.relative_to(root)),str(breeze.relative_to(root)),str(soundfont.relative_to(root))],adapt=["window crown and exterior petal motion","continuous spring room-air stem"],generate=["original 18-bar score","soft bird calls and cup contact"],rejected=["previous music and mix by owner feedback"],provider_calls=0))
# Compose a through-arranged miniature at 72 bpm, with a four-bar question and varying answers.
rng=random.Random(725)
def vlq(v):
    a=[v&127];v>>=7
    while v:a.append(128+(v&127));v>>=7
    return bytes(a[::-1])
events=[]
def event(beat,data):events.append((round(beat*480),bytes(data)))
def note(ch,pitch,t,dur,velocity):
    event(t,(144+ch,pitch,velocity));event(t+dur,(128+ch,pitch,0))
for ch,program,pan in [(0,0,54),(1,24,79),(2,32,61)]:
    event(0,(192+ch,program));event(0,(176+ch,10,pan));event(0,(176+ch,91,42))
chords=[(50,[54,57,61,64]),(47,[54,57,59,62]),(43,[54,57,59,62]),(45,[52,55,59,61]),
(50,[54,57,61,64]),(42,[52,57,61,64]),(43,[54,57,59,62]),(45,[52,57,59,62]),
(47,[54,57,61,62]),(42,[52,57,61,64]),(43,[54,57,59,66]),(40,[55,59,62,66]),
(45,[55,59,62,64]),(45,[55,57,61,64]),(50,[54,57,61,64]),(43,[54,57,59,62]),
(45,[52,55,59,61]),(50,[54,57,61,64])]
melodies=[[(.5,69,1.2),(2.25,73,.65),(3,71,.7)],[(.25,69,1.6)],[(1,66,.8),(2.5,69,1.15)],[(.75,68,1.3),(2.75,64,.8)],[],[(.5,69,1.1),(2,73,1.4)],[(0,74,1.5),(2.5,71,.8)],[(1,69,2)],[(.5,73,.9),(1.75,74,.8),(3,78,.65)],[(.25,76,1.8),(2.75,73,1)],[(.5,71,1.2),(2,69,1.3)],[],[(1,71,.7),(2,74,1.3)],[(.5,73,1.2),(2.5,69,1)],[(.25,66,1.3),(2,69,.7),(3,73,.55)],[(1,71,1.65)],[(0,69,1.4),(2,64,1.3)],[(.5,66,2.9)]]
for i,(bass,voicing) in enumerate(chords):
    t=i*4
    note(2,bass-12,t+.03,2.5+rng.random()*.5,48+rng.randrange(8))
    for j,p in enumerate(voicing):
        note(0,p,t+.08+j*.037,2.5+(i%3)*.18,42+rng.randrange(8))
    for off,p,dur in melodies[i]:note(0,p,t+off+.025,dur,57+rng.randrange(9))
    if i not in (0,3,7,11,17):
        for j,off in enumerate(([1.6,2.85] if i%3 else [.8,2.1,3.45])):
            note(1,voicing[(i+j)%4]+(12 if i%2 else 0),t+off,.65+rng.random()*.3,45+rng.randrange(8))
track=bytearray(b'\x00\xff\x51\x03'+(833333).to_bytes(3,'big'));prev=0
for tick,msg in sorted(events,key=lambda x:x[0]):
    track+=vlq(tick-prev)+msg;prev=tick
track+=b'\x00\xff\x2f\x00'
mid=work/"spring-study.mid"
mid.write_bytes(b'MThd'+struct.pack(">IHHH",6,0,1,480)+b'MTrk'+struct.pack(">I",len(track))+track)
synth=next((Path.home()/"tools/fluidsynth").rglob("fluidsynth.exe"))
run(synth,"-ni","-g","0.8","-r","48000","-F",work/"music.wav",soundfont,mid)
# Short field-like calls separated by air; a light ceramic contact follows the mug's return.
rate=48000
room=np.zeros((rate*60,2),np.float32)
for start,pitches,pan in [(6.8,[2250,2870],.68),(18.4,[2590],.58),(39.9,[2360,2750,2510],.72),(54.2,[2190,2600],.56)]:
    for j,p in enumerate(pitches):
        t=np.arange(round(rate*(.16+.025*j)))/rate
        f=p+(420-65*j)*np.sin(np.pi*t/t[-1])+60*np.sin(34*t)
        s=np.sin(2*np.pi*np.cumsum(f)/rate)*np.sin(np.pi*t/t[-1])**2*.024
        n=int(rate*(start+j*.33));room[n:n+len(t)]+=s[:,None]*np.array([1-pan,pan])
t=np.arange(rate//3)/rate
tap=.021*np.exp(-23*t)*(np.sin(2*np.pi*790*t)+.35*np.sin(2*np.pi*1550*t))
n=int(31.7*rate);room[n:n+len(t)]+=tap[:,None]*[.8,.55]
with wave.open(str(work/"details.wav"),"wb") as f:
    f.setparams((2,2,rate,0,"NONE",""));f.writeframes((room*32767).astype("<i2").tobytes())
def audiochain(source,dest,chain):
    run("ffmpeg","-v","error","-i",source,"-t","60","-af",chain+",aresample=48000","-ac",2,"-c:a","pcm_s24le",dest)
audiochain(work/"music.wav",work/"piano-guitar.wav","loudnorm=I=-19:LRA=10:TP=-3")
audiochain(breeze,work/"air.wav","lowpass=f=3500,highpass=f=80,loudnorm=I=-31:LRA=10:TP=-8")
mix=d/"study-mix.wav"
run("ffmpeg","-v","error","-i",work/"piano-guitar.wav","-i",work/"air.wav","-i",work/"details.wav","-filter_complex","[0:a][1:a][2:a]amix=inputs=3:duration=first:normalize=0,afade=t=in:d=0.4,afade=t=out:st=58.9:d=1.1,apad=whole_dur=60,atrim=duration=60,loudnorm=I=-16:LRA=9:TP=-2.4,aresample=48000[a]","-map","[a]","-c:a","pcm_s24le",mix)
# Warp only exterior foliage in two unobstructed crown regions. Smoothly pin the
# displacement at the wood frames, main branches and patch edges.
w,h=640,414;ox,oy=1190,8
def gust(t):return .62*math.sin(.76*t+.2)+.28*math.sin(1.37*t-1)+.21*math.sin(.33*t)
def transform(x,y,t):
    X=(x+ox)/2;Y=(y+oy)/2
    def blob(cx,cy,rx,ry):
        v=((X-cx)/rx)**2+((Y-cy)/ry)**2
        return max(0,1-v)**2
    field=blob(662,61,69,67)+blob(692,95,38,39)+blob(820,50,38,44)
    return x+field*15*gust(t),y+field*(9.0*gust(t-.5)+1.8*math.sin(1.06*t+X*.012))
cells=[(x,y,min(x+32,w),min(y+26,h)) for x in range(0,w,32) for y in range(0,h,26)]
petals=[(k*3.4+rng.uniform(-1,1),rng.uniform(0,1),rng.uniform(.8,1.22)) for k in range(-3,18)]
cropfile=work/"window.mkv"
dec=subprocess.Popen(["ffmpeg","-v","error","-i",str(video),"-vf",f"crop={w}:{h}:{ox}:{oy}","-an","-f","rawvideo","-pix_fmt","rgb24","-"],stdout=subprocess.PIPE)
enc=subprocess.Popen(["ffmpeg","-v","error","-f","rawvideo","-s",f"{w}x{h}","-r","24","-pix_fmt","rgb24","-i","-","-c:v","ffv1",str(cropfile)],stdin=subprocess.PIPE)
for i in range(1440):
    raw=dec.stdout.read(w*h*3)
    if len(raw)!=w*h*3:raise ValueError("short window input")
    t=i/24
    mesh=[]
    for x,y,r,b in cells:
        quad=[z for a,c in [(x,y),(x,b),(r,b),(r,y)] for z in transform(a,c,t)]
        mesh.append(((x,y,r,b),quad))
    frame=Image.frombytes("RGB",(w,h),raw).transform((w,h),Image.Transform.MESH,mesh,Image.Resampling.BILINEAR)
    # In the reading take, the original illustration has hanging petal marks
    # in clear sky. Reconstruct just the pink marks from the row's sky shade.
    # The coffee take already supplies moving petals and retains its own sky.
    if not 616 <= i < 804:
        pixels=np.array(frame)
        sky=pixels[222:379,12:259]
        colors=sky.astype(np.float32)
        sample=np.median(colors[:,74:219:4],axis=1,keepdims=True)
        pink=(colors[:,:,0]-colors[:,:,1])-(sample[:,:,0]-sample[:,:,1])
        amt=np.clip((pink-2.0)/9.0,0,1)
        amt*=np.clip((colors[:,:,0]-160)/35,0,1)
        sky[:]=np.clip(colors*(1-amt[:,:,None])+sample*amt[:,:,None],0,255).astype(np.uint8)
        frame=Image.fromarray(pixels)
    paint=ImageDraw.Draw(frame,"RGBA")
    for start,u,scale in petals:
        age=t-start
        if not 0<age<8:continue
        X=703+20*u-6.3*age+2.8*math.sin(1.5*age+u*4)+gust(t)*1.8
        Y=74+12*u+15.5*age+1.3*math.sin(age)
        x,y=X*2-ox,Y*2-oy
        fade=min(1,age/.7,(8-age)/1.2)
        a=(4.3+2.1*math.sin(2.1*age+u))*scale
        paint.polygon([(x-a,y),(x-1,y-3.4*scale),(x+a,y-1),(x+1,y+3.1*scale)],fill=(225,154,176,int(175*fade)))
    enc.stdin.write(frame.tobytes())
enc.stdin.close()
assert enc.wait()==0 and dec.wait()==0
out=d/(slug+".mp4")
run("ffmpeg","-v","error","-i",video,"-i",cropfile,"-i",mix,"-filter_complex",f"[0:v][1:v]overlay={ox}:{oy}[v]","-map","[v]","-map","2:a","-c:v","libx264","-threads","5","-preset","veryfast","-crf","17","-pix_fmt","yuv420p","-c:a","aac","-b:a","224k","-movflags","+faststart",out)
for a in (720,1080):
    run("ffmpeg","-v","error","-ss","5","-i",out,"-frames:v","1","-vf",f"scale=-2:{a}",d/f"thumbnail-{a*16//9}x{a}.jpg")
meta="Home Boy | Spring Air at the Study Window\nAlternative title: A Quiet Coffee and Cherry Blossoms\nDescription: A minute of spring study with original piano, nylon guitar, bass and soft outdoor air.\n#HomeBoy #StudyWithMe #SpringLofi\n"
for name in ("youtube-metadata.txt",slug+"-youtube-metadata.txt"):(d/name).write_text(meta)
save("bundle.json",dict(version=3,production_id=json.loads((d/"reuse-plan.json").read_text())["production_id"],duration_seconds=60,status="PENDING_INDEPENDENT_QA",video_path=out.name,audio_path=mix.name,sha256=sha(out),audio_sha256=sha(mix),timeline=prior["timeline"],dependencies={str(p.relative_to(root)):sha(p) for p in [parent,video,breeze,soundfont,mid,Path(__file__).resolve()]}))
print(d)


