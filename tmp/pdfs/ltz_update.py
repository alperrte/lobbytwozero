from pathlib import Path
import re,io,os,collections
import pypdf,pypdfium2 as pdf
from pypdf.generic import DecodedStreamObject
from pypdf.annotations import Link
from reportlab.pdfgen import canvas
from reportlab.lib.colors import HexColor,white,black
from reportlab.pdfbase import pdfmetrics as fm
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.lib.utils import ImageReader
from PIL import Image
dsk=Path.cwd().parent.parent
src=dsk/'LTZ-Gereksinim-Dokumani-Son.pdf'
logo=next(dsk.glob('WhatsApp Image 2026-12-18 at 09.31.22.jpeg'))
d=pdf.PdfDocument(src);r=pypdf.PdfReader(src)
assert len(d)==170
T={n:d[n-1].get_textpage().get_text_range() for n in range(1,171)}
norm=lambda s:' '.join(s.split()).replace(chr(0xfffe),'-')
for font,fn in [('T','times'),('B','timesbd'),('I','timesi'),('A','arial')]:fm.registerFont(TTFont(font,'C:/Windows/Fonts/'+fn+'.ttf'))
w=pypdf.PdfWriter()
ink=HexColor('#222222');rule=HexColor('#aab2bc');blue=HexColor('#234864');pale=HexColor('#eef3f6')
footer=re.compile(rb'BT\s*1 0 0 1 [\d.]+ 31.2 Tm(?:(?!\bET\b).)*\bET\b',re.S)
runs=re.compile(rb'BT\s*(?:1 0 0 1 |/[^\s]+ [\d.]+ Tf )([-\d.]+) ([-\d.]+) (?:Tm|TD)(?:(?!\bET\b).)*\bET\b',re.S)
def filepage(x=612,y=792):
 global buf,c,W,H
 W,H=x,y;buf=io.BytesIO();c=canvas.Canvas(buf,pagesize=(x,y));c.setFillColor(ink)
def closepage():
 c.save()
 return pypdf.PdfReader(buf).pages[0]
def wr(s,x,y,sz=11,f='T',color=ink):
 c.setFont(f,sz);c.setFillColor(color);c.drawString(x,y,s)
def ctr(s,y,sz=11,f='T'):
 wr(s,(W-fm.stringWidth(s,f,sz))/2,y,sz,f)
def para(s,x,y,maxw=453,sz=11,leading=15.5,face='T'):
 line=''
 for word in s.split():
  new=(line+' '+word).strip()
  if line and fm.stringWidth(new,face,sz)>maxw:
   wr(line,x,y,sz,face);line=word;y-=leading
  else:line=new
 if line:wr(line,x,y,sz,face);y-=leading
 return y
def title(s):wr(s,79.2,713,17,'B')
def pn(n):ctr(str(n),31.2)
def form(n):
 p=r.pages[n-1];return d[n-1].get_textpage(),p.get_contents().get_data()
def hit(n,needle):
 h=T[n].find(needle)
 if h<0:
  m=re.search(needle,T[n]);assert m,(n,needle);h=m.start()
 return d[n-1].get_textpage().get_charbox(h)
def remove_at(b,x,y,n):
 near=[m for m in runs.finditer(b) if abs(float(m[1])-x)<3 and -1<float(m[2])-y<4]
 assert len(near)==1,(n,x,y,[(m[1],m[2]) for m in near])
 m=near[0]
 return b[:m.start()]+b[m.end():],float(m[1]),float(m[2]),m[0]
cap={}
for n in range(59,169):
 m=re.search(r'Şekil\s+(\d+)\.\s*([^\r\n]+)',T[n])
 assert m and int(m[1])==n-58,(n,T[n][:400])
 cap[n]=(int(m[1]),norm(m[2]),m.start())
mapping={old:i for i,old in enumerate(list(range(1,29))+[40]+list(range(42,55))+list(range(29,40))+list(range(55,111)),1)}
body=list(range(8,52))+list(range(59,87))+[98]+list(range(100,113))+list(range(87,98))+list(range(113,171))
front_count=12
pages={n:i for i,n in enumerate(body,front_count+1)}
for n in range(100,108):assert n in pages
assert 99 not in body
def header(s,y=557):wr(s,57.6,y,12,'B')
def leaf(n):
 w.add_page(closepage())
def set_b(p,b):
 s=DecodedStreamObject();s.set_data(b);p.replace_contents(s)
def linefix(b,lo,hi):return runs.sub(lambda m:b'' if lo<float(m[2])<hi else m[0],b)
def caption(n,b):
 i,name,pos=cap[n];name=name.replace('Landing Page','Ana Sayfa')
 if mapping[i]==i and n!=119:return b
 page=d[n-1].get_textpage()
 x,y,*_=page.get_charbox(pos)
 b,ox,oy,z=remove_at(b,x,y,n)
 mt=re.search(rb'/[^ ]+ ([\d.]+) Tf',z)
 sz=float(mt[1]) if mt else 9
 if sz>15:sz=9
 s=f'Şekil {mapping[i]}. {name}'
 if abs(ox-57.6)<6:wr(s,ox,oy,sz,'B')
 else:ctr(s,oy,sz,'B')
 return b

tail=[
('5. Proje Yönetimi','5. Giriş',[
 'Bu bölüm, LobbyTwoZero için çalışma takvimini, örnek maliyet çerçevesini ve fazların teslim ölçütlerini sunar. Haftalar, plan başlangıcına göre göreli olarak verilmiştir. Bütçe değerleri tahmindir ve gerçekleşen gideri göstermez.',
 ('5.1. Gantt Şeması','GANTT'),
 ('5.2. Proje Bütçesi','BUDGET')]),
('5.3. Proje Faz Dağılımı','',[
 ('5.3. Proje Faz Dağılımı','PHASE'),
 ('5.4. Diğer Tablolar','OTHER')]),
('6. Projeye Özgü İçerik','6.1. Giriş',[
 'LobbyTwoZero, oyun keşfi, kişisel koleksiyon ve oyuncular arası etkileşimi ortak bir web arayüzünde birleştirir. Bu bölüm, kullanım adımlarını ve teslim öncesi kalite kontrollerini sistem modelleriyle ilişkilendirir.',
 ('6.2. Erişilebilirlik','Ekranlar klavyeyle baştan sona kullanılabilmeli ve odak göstergesi görünür olmalıdır. Form alanlarında görünür etiket, hata metinlerinde düzeltme yolu bulunmalıdır. Durumlar renk dışında metinle de ifade edilmelidir. Ekran okuyucuyla ad, rol ve durum duyuruları, %200 yakınlaştırmada yerleşim ve metin kontrastı test planına alınır.'),
 ('6.3. Kullanım Kılavuzu','Ana Sayfa üzerinden Oyun Keşfet alanına gidip tür, platform veya dil filtresi seçin. Bir oyunun ayrıntılarından gereksinimleri ve incelemeleri okuyun. Kişisel koleksiyon, inceleme, ilan ve topluluk işlemleri için hesabınızla giriş yapın. Kütüphanem alanında favorileri ve bitirilen oyunları düzenleyin.'),
 ('','Oyun Arkadaşı İlanları alanından ilan açabilir veya erişilebilir ilanları inceleyebilirsiniz. Mesajlaşma işlemleri sohbet üyeliğine bağlıdır. Etkinlik takviminde etkinliği seçin ve uygunluk, kontenjan ile varsa katılım kısıtlamasını ayrıntı ekranından kontrol edin. Hesap ve gizlilik seçenekleri için profilinizden Hesap Ayarları’nı açın.')]),
('6.4. Test Planı','',[
 'Plan, kabul kriterlerini doğrulanabilir senaryolara bağlar. Her çalıştırmada sürüm, ortam, kullanılan test verisi, beklenen ve gözlenen sonuç ile hata kaydı tutulur.',
 ('6.4. Test Planı','TEST'),
 ('6.5. Bakım Planı','Servis sağlık göstergeleri, hata oranı ve bekleyen iş kayıtları düzenli izlenir. Sürüm öncesinde yedek geri yükleme ve ortam uyumluluğu kontrol edilir. Veritabanı değişiklikleri sürümlü Flyway adımlarıyla yönetilir. Dış sağlayıcılarda hata eğilimi değiştiğinde ilgili akışlar ve sözleşme testleri yeniden değerlendirilir. Kritik hatalarda öncelik etkisini sınırlamak, nedeni kaydetmek ve düzeltmeyi doğrulamaktır.')]),
('7. Sonuç ve Tartışma','',[
 'Gereksinim analizi, oyun keşfi ile topluluk işlevlerinin ortak bir deneyimde nasıl sunulacağını, veri sahipliğini ve kullanıcıya dönük denetimleri tanımlar. Servis sınırları, modüllerin bağımsız geliştirilmesine imkân verir. Bu ayrım, veri paylaşımı ve dağıtık iş akışlarının açık sözleşmelere bağlanmasını gerektirir.',
 'Başarı ölçütleri kabul testleriyle değerlendirilmelidir. Özellikle harici katalog verisinin güncelliği, farklı izin düzeylerinde ekran davranışı ve kişiselleştirme için yeterli veri bulunmaması, uygulama sonuçlarını etkileyen koşullardır.',
 ('8. Mühendisliğin Zorlukları ve Problemleri','Entegrasyon kesintilerinde kullanıcı işlemlerinin durumu açıkça gösterilmelidir. Servis sınırlarını aşan işlemlerde kısmi başarısızlık ve yinelenen istekler tutarlılık riski yaratır. Katılım, içerik görünürlüğü ve yaş doğrulaması gibi kurallar servis sınırlarında doğrulanmalı, arayüz aynı kararları doğru yansıtmalıdır. Oyun ve donanım verisinde farklı sağlayıcıların biçimleri, veri kaynağı ve güncellik bilgisinin korunmasını gerektirir.')]),
('9. Referanslar','',[
 'Bölüm 1.5, modelleme standartları, rakip platformlar ve teknik entegrasyonlar için doğrudan bağlantıları içerir. Temel bilimsel ve proje içi kaynaklar aşağıda listelenmiştir.',
 'Object Management Group. (2017). Unified Modeling Language, sürüm 2.5.1.',
 'Chen, P. P. (1976). The Entity-Relationship Model—Toward a Unified View of Data. ACM Transactions on Database Systems, 1(1), 9–36. DOI 10.1145/320434.320440.',
 'World Wide Web Consortium. (2024). Web Content Accessibility Guidelines (WCAG) 2.2.',
 'LobbyTwoZero Proje Ekibi. Servis gereksinimleri, API kataloğu, mimari kararlar ve mühendislik kılavuzu. Proje deposu.',
 ('10. Ekler','Ek A, bu belgenin 3.4.6 bölümündeki kullanıcı arayüzü çizimlerinden ve ekran–servis izlenebilirlik tablosundan oluşur. Ek B için proje deposundaki docs/api.md, docs/architecture.md ve docs/servis-gereksinimleri/ dosyaları servis sözleşmeleri ve kapsam ayrıntılarını sağlar.')]),
('11. Biyografi','',[
 'Ekip üyeleri Doğuş Üniversitesi Yazılım Mühendisliği Bölümü kapsamında LobbyTwoZero projesini hazırlamıştır. Aşağıdaki kısa profiller, her üyenin projedeki çalışma alanlarını özetler.',
 ('Alper Temiz','Proje koordinasyonu ile donanım, öneri ve performans alanları.'),
 ('Nisa Camcı','Arayüz testleri ile topluluk, içerik ve etkinlik alanları.'),
 ('Umut Yeşilyurt','Proje dokümantasyonu ile sosyal işlevler, mesajlaşma ve oyun arkadaşı ilanları.'),
 ('Hamza Taşbay','Arka uç testleri ile oyun kataloğu, koleksiyon ve inceleme alanları.'),
 ('Kerem Kalyoncu','Kimlik doğrulama, kullanıcı hesabı ve e-posta işlevleri.')])]
tables_new={
 'GANTT':(40,'Önerilen 12 haftalık Gantt şeması',['İş paketi','1–2','3–4','5–6','7–8','9–10','11–12'],[
 ['Gereksinim analizi','●','','','','',''],['Mimari ve modelleme','●','●','','','',''],['Servis ve arayüz geliştirme','','●','●','●','',''],['Entegrasyon','','','','●','●',''],['Kabul testleri ve teslim','','','','','●','●']]),
 'BUDGET':(41,'Örnek proje bütçesi',['Kalem','Varsayım','Tahmini tutar'],[
 ['Geliştirme ve test ekipmanı','Mevcut dizüstü bilgisayarlar','0 TL'],['Sürüm denetimi ve geliştirme araçları','Mevcut hesaplar ve açık kaynak araçlar','0 TL'],['Demo barındırma','3 ay × 750 TL','2.250 TL'],['Alan adı','1 yıllık planlama karşılığı','750 TL'],['Beklenmeyen gider payı','Barındırma ve alan adının %15’i','450 TL'],['Toplam','Emek maliyeti hariç','3.450 TL']]),
 'PHASE':(42,'Önerilen proje faz dağılımı',['Faz','Hafta','Çıkış ölçütü'],[
 ['Analiz','1–2','Gereksinimler ve kabul ölçütleri gözden geçirildi'],['Tasarım','3–4','Servis sınırları ve arayüz akışları tanımlandı'],['Geliştirme','5–8','Öncelikli akışlar ve veri sözleşmeleri tamamlandı'],['Entegrasyon ve test','9–10','Servis, tarayıcı ve erişilebilirlik kontrolleri kaydedildi'],['Teslim','11–12','Kabul bulguları kapatıldı ve teslim belgeleri hazırlandı']]),
 'OTHER':(43,'Riskler ve izleme göstergeleri',['Risk','İzleme ve önlem'],[
 ['Harici sağlayıcı kesintisi','Zaman aşımı ve hata kayıtları izlenir. Alternatif akış doğrulanır.'],['Birden çok serviste kısmi işlem','Yinelenen istek ve geri alma senaryoları sınanır.'],['Görünürlük ve yetki sızıntısı','Yetkisiz rol ve sahiplik senaryoları test edilir.'],['Sayfa ve şekil eşleşmesinin bozulması','PDF tesliminden önce indeksler yeniden denetlenir.']]),
 'TEST':(44,'Kabul testi örnekleri',['Kapsam','Senaryo ve beklenen sonuç'],[
 ['Kimlik ve profil','Geçerli giriş tamamlanır. Yetkisiz hesap değişikliği reddedilir.'],['Oyun keşfi','Filtre seçilen platformu döndürür. Koleksiyon kaydı tekil kalır.'],['Topluluk ve etkinlik','Yetkisiz içerik görünmez. Katılım ve iptal kontenjanı tutarlı günceller.'],['Öneri','Onay geri çekilince sonuç kaydedilmez. İsteğe bağlı veri eksikliğinde yeterlilik denetlenir.'],['Erişilebilirlik','Odak sırası, etiketler, kontrast ve %200 yakınlaştırma doğrulanır.']])}
intro=[
 ('ÖNSÖZ','Bu çalışma, Doğuş Üniversitesi Yazılım Mühendisliği Bölümü YM 491 Araştırma Projesi kapsamında hazırlanmıştır. LobbyTwoZero projesi, oyuncuların farklı platformlara dağılan oyun keşfi, inceleme, sosyal iletişim ve donanım bilgisi ihtiyaçlarını ortak bir ortamda ele alır. Bu belge, proje kapsamını, kabul ölçütlerini ve sistem modellerini bir araya getirerek geliştirme ve doğrulama çalışmalarına temel sağlar.','Çalışma boyunca rehberlik eden danışmanımız Dr. Öğr. Üyesi Mustafa Zahid Gürbüz’e teşekkür ederiz.'),
 ('ÖZET','LobbyTwoZero, oyun keşfi, kişisel oyun koleksiyonu, inceleme, mesajlaşma ve topluluk işlevlerini bir araya getiren web tabanlı bir platformdur. Projenin amacı, oyuncuların oyun verilerine ulaşmasını, tercihlerini yönetmesini ve diğer oyuncularla etkileşim kurmasını kolaylaştırmaktır. Gereksinim analizi kullanıcı senaryolarını, işlevsel ve işlevsel olmayan gereksinimleri ve doğrulanabilir kabul ölçütlerini tanımlar. Sistem tasarımı, her servisin kendi verisini yönettiği mikroservis mimarisine dayanır. Kullanım durumu, sınıf, sıralama, durum ve varlık–ilişki diyagramları ile arayüz çizimleri, sistemin kapsamını ve beklenen davranışını açıklar.','Anahtar kelimeler — oyun keşfi, gereksinim analizi, mikroservis, oyuncu topluluğu'),
 ('SUMMARY','LobbyTwoZero is a web-based platform that brings together game discovery, personal game collections, reviews, messaging, and community features. The project aims to make it easier for players to access game information, manage their preferences, and interact with other players. The requirements analysis defines user scenarios, functional and non-functional requirements, and verifiable acceptance criteria. The system design follows a microservice architecture in which each service owns its data. Use case, class, sequence, state, and entity–relationship diagrams, together with interface designs, describe the scope and expected behavior of the system.','Keywords — game discovery, requirements analysis, microservices, player community')]

end_start=front_count+len(body)+1
orig_toc=[]
for ln in T[2].splitlines():
 m=re.match(r'(.+?)\.{3,}\s*(\d+)\s*$',ln)
 if m and not norm(m[1]).startswith(('3.4.','4.')):orig_toc.append((norm(m[1]),pages[int(m[2])]))
order_toc={'1.':0,'2.':1,'3.':2}
orig_toc.sort(key=lambda a:tuple(int(x) for x in re.match(r'[\d.]+',a[0])[0].strip('.').split('.')))
toc=[('Önsöz',2),('Özet',3),('Summary',4)]+orig_toc+[(s,pages[n]) for s,n in [
 ('3.4. Sistem Modelleri',50),('3.4.1. Senaryolar',50),('3.4.2. Kullanım Durumu Modelleri',51),
 ('3.4.3. Nesne Modeli',70),('3.4.4. Dinamik Model',98),('3.4.5. Veritabanı Modeli – ER Diyagramı',87),
 ('3.4.6. Kullanıcı Arayüzü Çizimleri',113),('3.4.6.1. Gezinme Yolları',113),('3.4.6.2. Ekran Modelleri',119),
 ('3.4.6.3. Ekran–Servis İzlenebilirliği',169),('4. Sözlük',170)]]+[(s,end_start+i) for i,ss in enumerate([
 ['5. Proje Yönetimi','5. Giriş','5.1. Gantt Şeması','5.2. Proje Bütçesi'],
 ['5.3. Proje Faz Dağılımı','5.4. Diğer Tablolar'],
 ['6. Projeye Özgü İçerik','6.1. Giriş','6.2. Erişilebilirlik','6.3. Kullanım Kılavuzu'],
 ['6.4. Test Planı','6.5. Bakım Planı'],
 ['7. Sonuç ve Tartışma','8. Mühendisliğin Zorlukları ve Problemleri'],
 ['9. Referanslar','10. Ekler'],['11. Biyografi']]) for s in ss]
fig=sorted((mapping[i],name.replace('Landing Page','Ana Sayfa'),pages[n]) for n,(i,name,_) in cap.items() if n in pages)
assert [i for i,_,_ in fig]==list(range(1,110))
tab=[]
for ln in T[7].splitlines():
 m=re.match(r'Tablo\s+(\d+)\.\s*(.+?)\.{3,}\s*(\d+)\s*$',ln)
 if not m:continue
 i,s,n=int(m[1]),norm(m[2]),int(m[3])
 if i not in (38,39):tab.append((i if i<38 else i-2,s,pages[n]))
assert len(tab)==39
k=3
for key in tables_new:
 n=end_start+({'GANTT':0,'BUDGET':0,'PHASE':1,'OTHER':1,'TEST':3}[key])
 i,name,*_=tables_new[key];tab.append((i,name,n))
# New preliminary pages
filepage()
im=Image.open(logo);c.drawImage(ImageReader(im),264,635,84,84,mask='auto',preserveAspectRatio=True,anchor='c')
for s,y,sz,f in [
 ('T.C. DOĞUŞ ÜNİVERSİTESİ',609,15,'B'),('MÜHENDİSLİK FAKÜLTESİ',586,13,'B'),('YAZILIM MÜHENDİSLİĞİ BÖLÜMÜ',566,13,'B'),
 ('LOBBYTWOZERO',509,31,'B'),('Oyun Odaklı Sosyal Platform',483,15,'T'),
 ('GEREKSİNİM ANALİZ BELGESİ',448,18,'B'),('YM 491 – Araştırma Projesi',421,13,'T'),
 ('HAZIRLAYANLAR',378,12,'B'),('Alper Temiz – 202303011110',353,12,'T'),('Nisa Camcı – 202303011102',330,12,'T'),
 ('Umut Yeşilyurt – 202303011089',307,12,'T'),('Hamza Taşbay – 202203011029',284,12,'T'),
 ('Kerem Kalyoncu – 202303011134',261,12,'T'),('DANIŞMAN',207,12,'B'),('Dr. Öğr. Üyesi Mustafa Zahid Gürbüz',184,13,'T'),
 ('İSTANBUL, 2026',108,12,'B')]:ctr(s,y,sz,f)
leaf(1)
for n,(head,*paras) in enumerate(intro,2):
 filepage();title(head);y=672
 for s in paras:y=para(s,79.2,y)-12
 pn(n);leaf(n)
links=[]
def idx(rows,heads,step,num0):
 for j,head in enumerate(heads):
  n=num0+j;filepage();title(head);y=676
  for s,target in rows[j*step:(j+1)*step]:
   f='B' if head.startswith('İÇİNDEKİLER') and re.match(r'^\d+\.\s+[A-ZÖÜŞİÇĞ]',s) else 'T'
   size=min(10.6,410/fm.stringWidth(s,f,1));wr(s,79.2,y,size,f)
   x=81.2+fm.stringWidth(s,f,size)
   c.setStrokeColor(rule);c.setLineWidth(.36);c.setDash(1,2);c.line(x,y+1,515,y+1);c.setDash()
   c.setFont('T',10.6);c.setFillColor(ink);c.drawRightString(532.8,y,str(target))
   links.append((n,target,(78,y-3,535,y+11)));y-=19.5
  pn(n);leaf(n)
idx(toc,['İÇİNDEKİLER','İÇİNDEKİLER (devam)'],28,5)
assert len(toc)<=56,len(toc)
idx([(f'Şekil {i}. {s}',n) for i,s,n in fig],['ŞEKİL LİSTESİ']+['ŞEKİL LİSTESİ (devam)']*3,28,7)
idx([(f'Tablo {i}. {s}',n) for i,s,n in tab],['TABLO LİSTESİ','TABLO LİSTESİ (devam)'],24,11)
assert len(w.pages)==front_count
for n in body:
 p=w.add_page(r.pages[n-1]);p_tp,dummy=form(n)
 b=p.get_contents().get_data()
 b,count=footer.subn(b'',b);assert count==1,(n,count)
 filepage(float(p.mediabox.width),float(p.mediabox.height))
 if n==12:
  b=b.replace(rb'3\0564\0565\0562',rb'3\0564\0566\0562')
 if n==51:
  b=b[:b.rindex(b'\nq\nBT',0,b.index(b'625.86 Tm'))]
  wr('3.4.2. Kullanım Durumu Modelleri',79.2,626,12,'B')
  para('Kullanım durumu diyagramları, oyuncuların, moderatörlerin ve dış hizmetlerin LobbyTwoZero ile hangi amaçlarla etkileştiğini gösterir. Şekil 1–11, aktörleri ve kullanım durumları arasındaki ilişkileri işlevsel alanlara göre sunar.',79.2,601)
 if n==70:
  b=linefix(b,500,565);header('3.4.3. Nesne Modeli')
  para('Sınıf diyagramları, her servisin iş alanındaki temel nesneleri, bu nesnelerin sorumluluklarını ve aralarındaki ilişkileri gösterir. Nesne sahipliği ilgili serviste kalır. Servisler arası kullanım, veri tabanına doğrudan erişim yerine tanımlı servis sözleşmelerine dayanır. Şekil 12–28, nesne modelini servis bazında sunar.',57.6,536,677,10.5,13)
 if n==87:
  b=linefix(b,496,570);header('3.4.5. Veritabanı Modeli – ER Diyagramı')
  para('Veritabanı modeli Chen gösterimiyle kavramsal düzeyde sunulur. Dikdörtgen varlığı, baklava ilişkiyi ve oval niteliği gösterir. Zayıf varlık sahibinin anahtarıyla birlikte tanımlanır. Şekil 43 gösterim kurallarını, Şekil 44 genel ilişkileri, Şekil 45–53 ise hesap, oyun, donanım ve topluluk alanlarının ayrıntılarını açıklar. Oturum, kilit ve olay kuyruğu gibi teknik tablolar kavramsal modelin dışında kalır.',57.6,543,677,10.5,13)
 if n==98:
  b=linefix(b,499,558);header('3.4.4. Dinamik Model',554)
  para('Sıralama diyagramları, kullanıcı işlemlerini sekiz etkileşim grubu üzerinden gösterir. İstemci istekleri API Gateway üzerinden iletilir. Her servis ayrı bir yaşam çizgisiyle gösterilir ve işlemler yukarıdan aşağıya okunur. Şekil 29 gösterim kurallarını, Şekil 30–37 etkileşimleri, Şekil 38–42 durum modellerini kapsar.',57.6,533,677,10.5,13)
 if n==108:
  b=linefix(b,484,542)
  para('Durum diyagramları, nesnelerin yaşam döngüsünü ve bir durumdan diğerine geçiş koşullarını gösterir. Geçiş etiketi “olay [koşul] / eylem” biçimindedir. Büyük harfli durum adları kodda ve veri tabanında kullanılan değerleri belirtir. Şekil 38 gösterimi açıklar. Şekil 39–42 hesap, oyun, içerik ve etkinlik durumlarını gösterir.',57.6,531,677,10.5,13)
 if n==113:
  b=linefix(b,485,568);header('3.4.6. Kullanıcı Arayüzü Çizimleri')
  para('Bu bölüm, kullanıcıların ekranlar arasında nasıl ilerlediğini ve temel işlemlere hangi koşullarda eriştiğini gösterir. Gezinme yolları Şekil 54–59, ekran çizimleri Şekil 60–109 arasındadır.',57.6,536,677,10.5,13)
  wr('3.4.6.1. Gezinme Yolları',57.6,484,11,'B')
  b=b.replace(b'162.2407 -233.9 Tm',b'176.4 -233.9 Tm').replace(b'(Landing Page) Tj',b'(Ana Sayfa) Tj')
 if n==119:
  b=linefix(b,455,565)
  wr('3.4.6.2. Ekran Modelleri',57.6,558.5,11,'B');wr('01. Giriş ve Tanıtım',57.6,544,11,'B');wr('01.01 Ana Sayfa',57.6,530,11,'B')
  para('Bu bölüm, LobbyTwoZero’nun 50 ekran çizimini işlevsel alanlarına göre sunar. Ana Sayfa, oyun keşfi ve topluluk deneyimini tanıtan açılış ekranıdır.',57.6,512,677,10.5,14)
 if n==169:
  b=b''
  wr('3.4.6.3. Ekran–Servis İzlenebilirliği',57.6,558.5,11,'B')
  para('Tablo 38, ekran çizimlerini ilgili servisler ve gereksinim gruplarıyla eşleştirir. Eşleştirme servis ve gereksinim grubu düzeyindedir.',57.6,545,677,10.5,13)
  wr('Tablo 38. Ekran tasarımları ile servis/gereksinim grubu eşleştirmesi',57.6,511,9,'B')
  group_rows=[]
  for ln in T[n].splitlines():
   m=re.fullmatch(r'(.* — )Şekil (\d+)–(\d+)',norm(ln))
   if m:group_rows.append(f'{m[1]}Şekil {mapping[int(m[2])]}–{mapping[int(m[3])]}')
  svc=['auth-service / mail-service','user-service','game-service','library-service','review-service','hardware-service','recommendation-service','performance-service + ortak web modülü','social-service','messaging-service','lfp-service','community-service','content-service','event-service']
  codes='AUTH/MAIL USER GAME LIB REV HW REC PERF SOC MSG LFP COM CONT EVT'.split()
  assert len(group_rows)==len(svc)
  y=501
  for j,row in enumerate([('Ekran grubu ve şekil aralığı','İlgili servis / modül','Gereksinim kod grubu')]+list(zip(group_rows,svc,codes))):
   x=57.6
   for cell,dx in zip(row,[310,209,158]):
    c.setFillColor(pale if j==0 else white);c.setStrokeColor(rule);c.setLineWidth(.35);c.rect(x,y-17,dx,17,stroke=1,fill=1)
    wr(cell,x+5,y-11.5,9,'B' if j==0 else 'T')
    x+=dx
   y-=17
  para('50 ekran çizimi Şekil 60–109 arasındadır. Ayrı ekranı bulunmayan yönetim, bildirim ve erişim denetimi işlevleri ilgili gereksinim tablolarında ve sistem modellerinde açıklanmıştır.',57.6,y-20,677,10.5,13)
 if n==170:
  x,y,*_=hit(n,r'Tablo\s+41')
  b,ox,oy,z=remove_at(b,x,y,n);ctr('Tablo 39. Açıklayıcı sözlük',oy,9,'B')
 if n in cap:b=caption(n,b)
 set_b(p,b);pn(pages[n]);p.merge_page(closepage())
def small_table(key,y):
 i,caption,heads,rows=tables_new[key]
 wr(f'Tablo {i}. {caption}',79.2,y,10,'B');y-=10
 cols={'GANTT':[156]+[49.6]*6,'BUDGET':[167,178,109],'PHASE':[102,61,291],'OTHER':[161,293],'TEST':[135,319]}[key]
 for j,row in enumerate([heads]+rows):
  rh=23 if key not in ('OTHER','TEST','PHASE') or j==0 else 34
  x=79.2
  for k,(s,wi) in enumerate(zip(row,cols)):
   c.setStrokeColor(rule);c.setFillColor(pale if j==0 or j%2==0 else white)
   c.setLineWidth(.35);c.rect(x,y-rh,wi,rh,stroke=1,fill=1)
   if s=='●':
    c.setFillColor(blue);c.rect(x+4,y-rh+5,wi-8,rh-10,stroke=0,fill=1)
   else:para(s,x+6,y-13,wi-12,9.5,11,'B' if j==0 else 'T')
   x+=wi
  y-=rh
 return y-20
for j,(head,sub,sections) in enumerate(tail):
 n=end_start+j;filepage();title(head);y=674
 if sub:wr(sub,79.2,y,12,'B');y-=23
 for item in sections:
  if isinstance(item,str):y=para(item,79.2,y)-12
  else:
   label,payload=item
   if label and label!=head:wr(label,79.2,y,12,'B');y-=18
   if payload in tables_new:y=small_table(payload,y)
   else:y=para(payload,79.2,y)-12
 assert y>=45,(head,y)
 pn(n);leaf(n)
for n,target,box in links:w.add_annotation(n-1,Link(rect=box,target_page_index=target-1))
assert len(w.pages)==end_start+len(tail)-1
out=Path('output/pdf');out.mkdir(parents=True,exist_ok=True)
dest=out/'LTZ-Gereksinim-Dokumani-Guncel.pdf'
w.write(dest)
print(dest,len(w.pages),len(toc))

