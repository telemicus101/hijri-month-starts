"""Makes the reference files for the engine's tests from NASA JPL's DE421, read by Skyfield (pip: skyfield skyfield-data)."""
import sys, datetime as D, numpy as np
from skyfield.api import wgs84, Loader
from skyfield_data import get_skyfield_data_path
from skyfield import almanac
from skyfield.searchlib import find_discrete
L=Loader(get_skyfield_data_path()); ts=L.timescale(builtin=True); e=L('de421.bsp'); sun,moon,earth=e['sun'],e['moon'],e['earth']; out=sys.argv[1]
def ut1(t):
    jd=t.ut1; return (D.datetime(2000,1,1,12)+D.timedelta(days=jd-2451545.0)).isoformat(timespec='seconds')+'Z'
f=almanac.moon_phases(e)
with open(out+'/new-and-full-moons-de421.csv','w') as w:
    w.write('phase,time\n')
    t,p=find_discrete(ts.ut1(1901),ts.ut1(2050),f)
    for a,b in zip(t,p):
        if b in(0,2): w.write(f"{('new','','full')[b]},{ut1(a)}\n")
P=dict(Makkah=(21.42,39.83,0),London=(51.5,-0.13,0),CapeTown=(-33.9,18.4,0),Jakarta=(-6.2,106.8,0),LosAngeles=(34.05,-118.25,0),Auckland=(-36.85,174.76,0),Apia=(-13.83,-171.77,0),Quito=(-0.18,-78.47,0),Tromso=(69.65,18.96,0),Hilltop=(30.4,35.5,1700))
rng=np.random.default_rng(1); w=open(out+'/evenings-de421.csv','w'); w.write('place,latitude,longitude,elevation,date,sunset,moonset,moon_altitude,sun_altitude,elongation,elongation_here,width,azimuth_difference\n')
for n,(la,lo,h) in P.items():
    o=earth+wgs84.latlon(la,lo,elevation_m=h); lim=-0.8333-1.76/60*h**.5
    for y in sorted(rng.choice(np.arange(1901,2050),9,replace=False)):
        t0,p=find_discrete(ts.ut1(int(y),int(rng.integers(1,12))),ts.ut1(int(y)+1,3),f)
        nm=[a for a,b in zip(t0,p) if b==0][0]; k=int(rng.integers(0,3))
        d=(D.datetime(2000,1,1,12)+D.timedelta(days=nm.ut1-2451545.0)).date()+D.timedelta(days=k)
        noon=ts.ut1(d.year,d.month,d.day,12-lo/15); jj=noon.ut1+np.arange(0,1.6,1/1440.)
        tt=ts.ut1_jd(jj); sa=o.at(tt).observe(sun).apparent().altaz()[0].degrees; day=jj<noon.ut1+.5
        def cross(a,mask):
            i=np.where((a[:-1]>lim)&(a[1:]<=lim)&mask[:-1])[0]
            return None if len(i)==0 else jj[i[0]]+(a[i[0]]-lim)/(a[i[0]]-a[i[0]+1])/1440
        s=cross(sa,day); row=[n,la,lo,h,d]
        if s is None: w.write(','.join(map(str,row))+',,,,,,,,\n'); continue
        ma=o.at(tt).observe(moon).apparent().altaz()[0].degrees; ms=cross(ma,jj>=s)
        t=ts.ut1_jd(s); up=o.at(t).observe(moon).apparent().altaz()[0].degrees>lim
        S=o.at(t).observe(sun).apparent(); M=o.at(t).observe(moon).apparent(); g=earth.at(t)
        el=g.observe(sun).apparent().separation_from(g.observe(moon).apparent()).degrees; et=S.separation_from(M).degrees
        wd=np.degrees(np.arcsin(1737.4/M.distance().km))*60*(1-np.cos(np.radians(et)))
        az=(M.altaz()[1].degrees-S.altaz()[1].degrees+180)%360-180
        w.write(','.join(map(str,row+[ut1(t), ut1(ts.ut1_jd(ms)) if up and ms and ms<s+1 else '']))+',%.4f,%.4f,%.4f,%.4f,%.4f,%.4f\n'%(M.altaz()[0].degrees,S.altaz()[0].degrees,el,et,wd,az))
w.close()
# Moonrises of whole UTC days. A day can have none, because the Moon rises some 50 minutes later every day.
rng=np.random.default_rng(2); w=open(out+'/moonrises-de421.csv','w'); w.write('place,latitude,longitude,elevation,date,moonrise\n')
for n,(la,lo,h) in P.items():
    o=earth+wgs84.latlon(la,lo,elevation_m=h); lim=-0.8333-1.76/60*h**.5
    for _ in range(15):
        d=D.date(int(rng.integers(1901,2050)),1,1)+D.timedelta(days=int(rng.integers(0,365)))
        jj=ts.ut1(d.year,d.month,d.day).ut1+np.arange(0,1441)/1440.; a=o.at(ts.ut1_jd(jj)).observe(moon).apparent().altaz()[0].degrees
        i=np.where((a[:-1]<=lim)&(a[1:]>lim))[0]
        r=None if len(i)==0 else jj[i[0]]+(lim-a[i[0]])/(a[i[0]+1]-a[i[0]])/1440
        w.write(f"{n},{la},{lo},{h},{d},{'' if r is None else ut1(ts.ut1_jd(r))}\n")
w.close()
