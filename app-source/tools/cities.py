"""Makes app/src/main/assets/cities.tsv from the GeoNames cities15000 list (CC BY 4.0), as packaged in geonamescache."""
import geonamescache, unicodedata, sys, zlib, re
c=[x for x in geonamescache.GeonamesCache(min_city_population=15000).get_cities().values()]
def norm(s): return ''.join(ch for ch in unicodedata.normalize('NFD',s) if not unicodedata.combining(ch)).lower()
AR=re.compile(r'^[\u0621-\u064a \-]+$')
c.sort(key=lambda x:-x['population'])
zones=sorted({x['timezone'] for x in c}); zi={z:i for i,z in enumerate(zones)}
lines=['\t'.join(zones)]
# Other English spellings that people are likely to type.
ALIASES={('Makkah','SA'):'Mecca',('Madinah','SA'):'Medina',('Marrakesh','MA'):'Marrakech',('Fes','MA'):'Fez',('Mumbai','IN'):'Bombay',
 ('Kolkata','IN'):'Calcutta',('Chennai','IN'):'Madras',('Kyiv','UA'):'Kiev',('Jerusalem','IL'):'Al-Quds',('Ho Chi Minh City','VN'):'Saigon',('Munich','DE'):'Munchen',('Cologne','DE'):'Koln'}
def ascii(s): return ''.join(ch for ch in unicodedata.normalize('NFD',s.replace('’',"'").replace('‘',"'").replace('ı','i').replace('ł','l').replace('ø','o').replace('ß','ss').replace('đ','d')) if not unicodedata.combining(ch))
MUSLIM=set('SA EG MA DZ TN LY SD SS SO DJ MR ML NE SN GM GN NG TD ER ET TR SY LB JO PS IQ IR KW BH QA AE OM YE PK AF BD IN ID MY BN UZ TJ KG TM KZ AZ AL XK BA GB'.split())
for x in c:
    alts=[]; seen=[norm(x['name'])]
    ar=[a for a in x['alternatenames'] if AR.match(a)]
    big=x['population']>=(100000 if x['countrycode'] in MUSLIM else 500000)
    if ascii(x['name'])!=x['name']: alts.append(ascii(x['name']))
    if (x['name'],x['countrycode']) in ALIASES: alts.append(ALIASES[(x['name'],x['countrycode'])])
    if big: alts+=ar[:3]
    lines.append('\t'.join([x['name'],x['countrycode'],f"{x['latitude']:.2f}",f"{x['longitude']:.2f}",str(zi[x['timezone']]),'|'.join(alts)]).rstrip('\t'))
t='\n'.join(lines)+'\n'
open(sys.argv[1],'w',encoding='utf8').write(t); b=t.encode(); print(len(c),len(b),len(zlib.compress(b,9)),len(zones))
for l in lines[1:]:
    if re.match(r'(Mecca|Makkah|London|Medina|Cairo|Casablanca|Jakarta|Istanbul)\t',l): print(l)
