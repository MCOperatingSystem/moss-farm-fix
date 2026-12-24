#!/usr/bin/env python3
"""Runs stone generators on a real dedicated server and prints what they made.

Usage: test_server.py MINECRAFT PORT [MOD_JAR]   (uses PORT and PORT+1; needs Java 21 and 25)
"""
import os,re,socket,struct,subprocess,sys,time,urllib.request,shutil,collections
mc,port=sys.argv[1],int(sys.argv[2]); mod=sys.argv[3] if len(sys.argv)>3 else None
root=os.path.abspath("run/test"); d=f"{root}/{mc}-{'mod' if mod else 'vanilla'}"; shutil.rmtree(d,ignore_errors=True); os.makedirs(d+"/mods")
launcher=f"{root}/launch-{mc}.jar"
if not os.path.exists(launcher):
    urllib.request.urlretrieve(f"https://meta.fabricmc.net/v2/versions/loader/{mc}/0.20.1/1.1.1/server/jar",launcher)
if mod: shutil.copy(mod,d+"/mods")
open(d+"/eula.txt","w").write("eula=true\n")
open(d+"/server.properties","w").write(f"""online-mode=false
server-ip=127.0.0.1
server-port={port}
enable-rcon=true
rcon.port={port+1}
rcon.password=x
level-type=minecraft:flat
generate-structures=false
max-tick-time=-1
pause-when-empty-seconds=-1
broadcast-rcon-to-ops=false
""")
java="/usr/lib/jvm/java-%d-openjdk-amd64/bin/java"%(21 if mc=="1.21.11" else 25)
log=open(d+"/out.log","w")
p=subprocess.Popen([java,"-Xmx1500M","-jar",launcher,"nogui"],cwd=d,stdout=log,stderr=subprocess.STDOUT,stdin=subprocess.PIPE)
try:
    s=None
    for _ in range(300):
        if p.poll() is not None: raise SystemExit("server died, see "+d)
        if "RCON running" in open(d+"/out.log").read(): break
        time.sleep(.5)
    s=socket.create_connection(("127.0.0.1",port+1)); s.settimeout(30)
    def pk(t,b): b=b.encode(); s.sendall(struct.pack("<iii",len(b)+10,1,t)+b+b"\0\0")
    def rd():
        def n(k):
            o=b""
            while len(o)<k:
                c=s.recv(k-len(o))
                if not c: raise EOFError
                o+=c
            return o
        l,=struct.unpack("<i",n(4)); return n(l)[8:-2].decode()
    def c(x): pk(2,x); return rd()
    pk(3,"x"); rd()
    def must(x):
        r=c(x)
        if re.search("Unknown|Incorrect|Invalid|not loaded|Expected",r): raise SystemExit(f"{x} -> {r}")
        return r
    r=must("time query gametime")
    now=lambda: int(re.findall(r"\d+",c("time query gametime"))[-1])
    def step(n):
        a=now(); must(f"tick step {n}")
        while now()<a+n: time.sleep(.01)
    def block(x,y,z,names="stone cobblestone obsidian lava water air moss_block".split()):
        for b in names:
            if c(f"execute if block {x} {y} {z} {b}").startswith("Test passed"): return b
        return "?"
    must("tick rate 200")
    c("gamerule minecraft:random_tick_speed 0"); c("gamerule randomTickSpeed 0")
    must("forceload add -32 -16 47 175"); time.sleep(4)
    must("tick freeze"); time.sleep(.5)
    K=40; out={}
    # A: piston takes the stone away k ticks after something updated the lava
    for k in range(K):
        z=k*4
        must(f"fill -4 99 {z-1} 2 103 {z+2} glass")
        must(f"setblock -2 100 {z} sticky_piston[facing=east]"); must(f"setblock -1 100 {z} air")
        must(f"setblock 0 100 {z} stone"); must(f"setblock -2 101 {z} redstone_block")
        must(f"setblock 0 100 {z+1} water"); must(f"setblock 0 101 {z} lava")
        # B: four blocks in a row, water only at the end
        must(f"fill 9 99 {z-1} 16 103 {z+2} glass"); must(f"fill 10 100 {z} 13 100 {z} stone")
        must(f"setblock 14 100 {z} water"); must(f"fill 10 101 {z} 13 101 {z} lava")
    step(100)
    for k in range(K):
        z=k*4; must(f"setblock 0 102 {z} white_stained_glass"); must(f"fill 10 102 {z} 13 102 {z} white_stained_glass")
    for k in range(K):
        z=k*4; must(f"setblock -2 101 {z} glass"); must(f"fill 10 100 {z} 13 100 {z} air"); step(1)
    step(250)
    A=[block(0,100,k*4) for k in range(K)]; B=[[block(x,100,k*4) for x in range(10,14)] for k in range(K)]
    print(mc,"mod" if mod else "vanilla")
    print(" piston generator:",dict(collections.Counter(A)),"bad phases:",[k for k in range(K) if A[k]!="stone"])
    print(" bad rows",[(k,b) for k,b in enumerate(B) if set(b)!={"stone"}][:4]); print(" 4-long generator: rows all stone:",sum(set(b)=={"stone"} for b in B),"of",K,"cobble:",sum(b.count("cobblestone") for b in B))
    # D: things that must stay as they are in vanilla
    must("fill 20 99 0 28 103 8 glass")
    must("fill 21 100 1 26 100 1 air"); must("setblock 21 100 1 water"); must("setblock 26 100 1 lava"); must("setblock 23 99 1 air"); must("setblock 24 100 1 air")   # cobble generator, sideways
    must("fill 21 100 3 21 102 3 air"); must("setblock 21 102 3 lava")                                    # lava just falling
    must("setblock 24 100 3 water"); must("setblock 24 101 3 lava")                                       # plain stone generator
    step(200)
    print(" sideways:",[block(x,100,1) for x in range(21,27)]," falling:",[block(21,y,3) for y in (100,101,102)]," plain:",block(24,100,3))
    must("tick unfreeze"); 
    # C: water in a chunk that is loaded but not ticking. forced 20 -> 21 ticks blocks, 22 doesn't
    must("forceload add 320 320"); must("forceload add 352 320"); time.sleep(3)
    must("fill 350 99 319 353 103 321 glass"); must("setblock 351 100 320 stone"); must("setblock 352 100 320 water"); must("setblock 351 101 320 lava")
    time.sleep(1); must("forceload remove 352 320"); time.sleep(3)
    must("setblock 351 100 320 air"); time.sleep(2); r1=block(351,100,320)
    must("forceload add 352 320"); time.sleep(3)
    print(" water's chunk not ticking:",r1,"-> ticking again:",block(351,100,320))
    e=re.findall(r".*(?:ERROR|Exception|mixin.*fail).*",open(d+"/out.log").read()); print(" log errors:",e[:3])
finally:
    p.terminate(); p.wait(60)
