import os,re,json,collections,posixpath,urllib.parse
from libzim.reader import Archive
from libzim.search import Query,Searcher
from libzim.suggestion import SuggestionSearcher
a=Archive('wiki.zim'); os.makedirs('out/f',exist_ok=True)
print('entries',a.all_entry_count,'articles',a.article_count,'media',a.media_count,'main',a.main_entry.get_item().path,'ft',a.has_fulltext_index,'ti',a.has_title_index)
for k in a.metadata_keys:
    if 'Illustr' not in k: print(k,a.get_metadata(k)[:300])
def se(q):
    s=Searcher(a).search(Query().set_query(q)); return s.get_estimated_matches(),[p if isinstance(p,str) else p.title for p in s.get_results(0,12)]
def su(q):
    s=SuggestionSearcher(a).suggest(q); return s.get_estimated_matches(),[p if isinstance(p,str) else p.title for p in s.get_results(0,12)]
for q in ['heart attack','tension pneumothorax','ibuprofen dose','snake bite treatment','low blood sugar','tourniquet','diarrhea','rash after hiking']: print(q,se(q),su(q))
c=collections.Counter(); sz=collections.Counter(); heads=[]; arts=[]; red=0
for i in range(a.all_entry_count):
    e=a.get_entry_by_id(i)
    if e.is_redirect: red+=1; continue
    it=e.get_item(); m=it.mimetype.split(';')[0]; c[m]+=1; sz[m]+=it.size
    if m=='text/html': arts.append((it.path,e.title,it.size))
    elif 'css' in m or 'javascript' in m: heads.append((it.path,m,it.size))
print(c.most_common(20)); print({k:v//1e6 for k,v in sz.most_common(20)}); print('redirects',red); print(heads[:80])
open('out/titles.txt','w').write('\n'.join(f'{p}\t{t}\t{s}' for p,t,s in arts)); print(len(arts),arts[:5])
W=['Myocardial_infarction','Tourniquet','Tension_pneumothorax','Pneumothorax','Ibuprofen','Anaphylaxis','Hypothermia','Snakebite','Paracetamol','Cardiopulmonary_resuscitation','Bone_fracture','Diabetes','Concussion','Tick-borne_disease','Lyme_disease','Heat_stroke','Epinephrine_(medication)','Human_skeleton','Appendicitis','Influenza',a.main_entry.get_item().path]
man={}; q=list(W); seen=set()
def res(p):
    if not a.has_entry_by_path(p): return None
    e=a.get_entry_by_path(p); h=0
    while e.is_redirect and h<5: e=e.get_redirect_entry(); h+=1
    return e.get_item()
while q:
    p=q.pop(0)
    if p in seen: continue
    seen.add(p); it=res(p)
    if not it: print('none',p); continue
    b=bytes(it.content); f=str(len(man)); open('out/f/'+f,'wb').write(b); man[p]=[f,it.mimetype,it.title,it.path]
    if 'html' in it.mimetype or 'css' in it.mimetype:
        t=b.decode('utf8','ignore'); base=posixpath.dirname(it.path)
        for u in set(re.findall(r'''(?:src|href)=["']([^"'#?]+)''',t) if 'html' in it.mimetype else re.findall(r'url\(["\']?([^"\')#?]+)',t)):
            if u.startswith(('http','data:','//','mailto')): continue
            r=posixpath.normpath(posixpath.join(base,urllib.parse.unquote(u))); i2=res(r)
            if i2 and 'html' not in i2.mimetype: q.append(r)
json.dump(man,open('out/man.json','w')); print(len(man))
