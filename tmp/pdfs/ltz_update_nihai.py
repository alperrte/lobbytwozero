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
('5. Proje Yönetimi','',['GANTT']),
 ('5.2. Proje Bütçesi','',[('5.2. Proje Bütçesi','BUDGET')]),
('5.3. Proje Faz Dağılımı','',[
 ('5.3. Proje Faz Dağılımı','PHASE'),
 ('5.4. Diğer Tablolar','OTHER')]),
('6. Projeye Özgü İçerik', '6.1. Giriş', ['LobbyTwoZero’nun temel kullanım zinciri, bir oyunu keşfetmekle başlar ve oyun ayrıntısını değerlendirme, kişisel koleksiyonu düzenleme, inceleme yazma veya birlikte oynayacak kişileri bulma adımlarıyla devam eder. Oyun ayrıntısı bu işlemlerin ortak bağlamıdır. Kullanıcı bir oyunun platform ve dil desteğini katalogdan inceleyebilir, topluluk görüşlerini okuyabilir ve uygun bir oyun arkadaşı ilanına erişebilir.', 'Hesap açmadan erişilebilen katalog ve içeriklerle, oturum gerektiren kayıt ve etkileşim işlemleri arasında açık bir geçiş tasarlanır. Profil görünürlüğü, sohbet üyeliği, etkinlik uygunluğu ve yetişkin içerik tercihi, ilgili işlemin erişim koşulunu belirler. Arayüz, bir işlemin tamamlanması için hangi koşulun eksik olduğunu mümkün olduğunda açıklamalıdır.', 'Bu bölümdeki kullanım adımları 3.4.6’daki ekran çizimleriyle, test koşulları ise 3.2 ve 3.3’teki gereksinimlerle birlikte okunur. Çizimler hedef akışları gösterir. Test planı, bu akışlarda ölçülecek davranışı ve kaydedilecek kanıtı tanımlar.', ('6.2. Erişilebilirlik', 'Oyun keşfi, kayıt, inceleme, mesajlaşma ve etkinlik akışları klavye ve ekran okuyucuyla sınanmalıdır. Klavyeyle ilerlerken odak, görsel okuma sırasını takip etmeli ve her etkileşimde görünür olmalıdır. Filtre menüsü veya iletişim kutusu kapatıldığında odak, işlemi başlatan denetime geri dönmelidir.'), ('', 'Katalog kartındaki oyun adı ve bağlantının amacı erişilebilir bir adla sunulmalıdır. Kapak görseli aynı adı tekrarlıyorsa ekran okuyucuda yinelenen duyuruya yol açmamalıdır. Beğeni, katılım, hata ve uygunluk durumları metin veya erişilebilir durum bilgisiyle aktarılmalı, yalnızca renge bırakılmamalıdır.'), ('', 'Kayıt ve içerik formlarında alan etiketleri, zorunluluk bilgisi ve düzeltilebilir hata mesajları ilişkilendirilmelidir. Arama sonucu sayısı, başarılı koleksiyon ekleme ve gönderim hatası gibi durum değişimleri, kullanıcı odağını gereksiz yere taşımadan bildirilebilmelidir. Açık ve koyu temalarda kontrast, %200 yakınlaştırmada yerleşim ve dar ekranda yeniden akış gözden geçirilir. AA hedefinin ölçütleri Ek C’de verilmiştir.')]),
('6.3. Kullanım Kılavuzu', '', [('Oyun keşfi ve kişisel koleksiyon', 'Ana Sayfa’dan Oyun Keşfet alanını açın. Aramayı tür, platform veya dil filtresiyle daraltın. Bir oyunu seçerek ayrıntıları, desteklenen platformları ve varsa kullanıcı incelemelerini okuyun. Oyunu kaydetmek için oturum açın ve kayıtlarınızı Kütüphanem, Favorilerim veya Bitirdiğim Oyunlar ekranında yönetin.'), ('Hesap, profil ve gizlilik', 'Kayıt Ol veya Giriş Yap ekranından uygun kimlik doğrulama yolunu seçin. E-posta ile kayıtta doğrulama akışını tamamlayın. Profil görünümünden profil düzenleme ve Hesap Ayarları’na erişin. Kütüphane görünürlüğü ve diğer profil seçeneklerinin, farklı kullanıcıların görüntüleyebileceği alanları etkilediğini unutmayın.'), ('İnceleme ve topluluk', 'Oyun ayrıntısından oyun incelemelerine geçin. Oturum açtıktan sonra kendi incelemenizi yazabilir ve ilgili ekran üzerinden düzenleyebilirsiniz. Topluluk akışında gönderi ayrıntısını açarak yorumları okuyun. İçerik kurallarını ihlal eden kayıtları mevcut raporlama seçeneğinden bildirin.'), ('Oyun arkadaşı ve mesajlaşma', 'Oyun Arkadaşı İlanları ekranında oyun, platform veya rol bilgisine göre uygun ilanı arayın. Kendi ilanınızı oluştururken birlikte oynanacak oyun ve gerekli katılım bilgilerini girin. İlanlarım sayfasından kendi ilanlarınızı izleyin. Sohbet içerikleri ilgili konuşmanın üyelik ve erişim kurallarına bağlıdır.'), ('Etkinlikler ve kişiselleştirilmiş öneriler', 'Etkinlikleri Keşfet veya Etkinlik Takvimi alanından bir etkinliğe gidin. Ayrıntı sayfasında tarih, kontenjan ve katılım koşullarını inceleyin. Katılım durumunuzu Katılımlarım ve Geçmiş ekranından kontrol edin. İptalden kaynaklanan kısıtlamayı Katılım Durumu ve Kısıtlamalar ekranında görüntüleyin. Öneriler alanında ise gerekli onayı ve tercihleri kontrol edin. Sonuç boşsa kullanılabilir tercih ve koleksiyon bilgilerini gözden geçirin.'), ('İşlem tamamlanmadığında', 'Form hatasında işaretlenen alanı düzeltin. Yetki, üyelik veya kontenjan nedeniyle kapanan bir işlemde, ayrıntı sayfasındaki güncel durumu kontrol edin. Bir gönderim başarısız görünüyorsa işlemi tekrar etmeden önce ilgili listede yeni bir kayıt oluşup oluşmadığını kontrol edin.')]),
('6.4. Test Planı', '', ['Test planı; gereksinim kodunu, ön koşulu, girdiyi, beklenen sonucu ve gözlenen sonucu aynı test kaydında birleştirir. Testler gerçek kullanıcı bilgisi içermeyen örnek hesaplar ve denetimli servis yanıtlarıyla yürütülür. Her kayıt için uygulama sürümü, ortam, test verisi ve varsa hata kaydı bilgisi tutulur.', ('Test seviyeleri', 'Birim testleri servis kuralları ve durum dönüşümlerini kapsar. Entegrasyon testleri API, veri tabanı ve servis sözleşmelerinin birlikte davranışını inceler. Tarayıcı testleri giriş, katalog, koleksiyon ve topluluk gibi akışları kullanıcı açısından sınar. Proje belgelerinde arka uç için JUnit ve Spring Boot Test, arayüz için Vitest ve Testing Library, uçtan uca akışlar için Playwright belirtilmiştir.'), ('Olumsuz senaryolar', 'Aynı isteğin yeniden gönderilmesi, erişim yetkisinin kaldırılması, iki kullanıcının son kontenjan için aynı anda işlem yapması ve dış kaynağın zaman aşımına uğraması denenir. Erişilemeyen isteğe bağlı öneri kaynağında yeterli izinli veriyle devam davranışı sınanır. Zorunlu veri eksikliğinde sonuç veya hata durumu ve öneri gerekçesinin içeriği kontrol edilir.'), ('6.4. Test Planı', 'TEST'), ('Kabul değerlendirmesi', 'Her senaryonun sonucu başarılı, hatalı veya engellendi olarak kaydedilir. Engellenen testin nedeni belirtilir ve başarı oranına geçirilmez. Düzeltme sonrasında özgün hata adımı tekrar edilir, ardından ilgili akışlar için regresyon testi çalıştırılır. Tablo 44 yürütülecek kontrolleri örnekler. Gerçekleşen test sonuçları ayrıca kaydedilir.')]),
('6.5. Bakım Planı', '', ['Bakım kapsamı, servislerin çalışır durumda kalmasını, veri bütünlüğünün korunmasını ve dış sistemlerdeki değişikliklere uyum sağlanmasını içerir. Her sorun için etkilenen akış, sorumlu servis, kullanıcı etkisi ve çözüm önceliği belirlenir. Düzenli bakım ve olay müdahalesi ayrı kayıtlarla izlenir.', ('Sağlık göstergeleri ve olay müdahalesi', 'Servis sağlığı, başarısız istekler, yanıt süresi ve bekleyen olay kayıtları izlenir. Örneğin mesaj gönderimi başarılı olduğu hâlde bildirim gecikiyorsa, önce mesajın kalıcı durumu kontrol edilir, ardından bildirim akışı incelenir. Etkin bir olayda kullanıcıya yansıyan etki belirlenir. Geçici önlemin etkisi, düzeltme öncesi ve sonrası aynı akış üzerinden doğrulanır.'), ('Sürüm ve veri tabanı değişiklikleri', 'Veri tabanı değişiklikleri Flyway dosyalarıyla sürümlenir. Uygulanmış değişiklik yeniden yazılmadan sonraki değişiklik ayrı bir migration olarak ele alınır. Yayımdan önce şema, bağlantı ayarları ve servis sözleşmeleri deneme ortamında kontrol edilir. Uygulama sürümünü geri alma ile veri tabanı düzeltmesi ayrı kararlar olarak değerlendirilir.'), ('Yedekleme ve geri yükleme', 'Her servisin veri sahipliği dikkate alınarak yedekleme kapsamı ve erişim sorumluluğu kayda alınır. Geri yükleme denemesinde örnek veri okunur, servis açılışı doğrulanır ve bağımlı sorgular çalıştırılır. Saklama süreleri, erişim yetkileri ve kişisel veri silme işlemlerinin yedeklerdeki etkisi ilgili süreçlerle birlikte gözden geçirilir.'), ('Sağlayıcı ve belge bakımı', 'Kimlik ve katalog sağlayıcılarının yanıt biçimi, kullanım koşulları ve erişim politikaları değiştiğinde ilgili uyarlayıcı ile test verileri güncellenir. API davranışındaki değişiklik gereksinim, API kataloğu ve etkilenen ekran açıklamalarına birlikte yansıtılır. Bakım kapanışında doğrulama sonucu ve açık kalan işler kaydedilir.'), ('Kontrol sıklığı ve sorumluluk', 'Önerilen düzende günlük kontrolde başarısız istekler, servis sağlık uyarıları ve büyüyen iş kuyrukları incelenir. Haftalık kontrolde dış sağlayıcı hata eğilimleri, bağımlılık güncellemeleri ve son yedeklerin durumu gözden geçirilir. Servis sahibi bulguyu inceler. Birden fazla servis etkileniyorsa sorumlular birlikte öncelik ve düzeltme sırasını belirler.'), ('Sürüm sonrası doğrulama ve olayın kapatılması', 'Sürümden sonra giriş, katalog sorgusu ve değişen servis akışı örnek veriyle çalıştırılır. Yayımdan önceki ve sonraki hata göstergeleri karşılaştırılır. Sorun sürüyorsa, etkilenen kapsam ve güvenli geri dönüş seçeneği değerlendirilir. Bir olay, kullanıcıya yansıyan belirti yeniden üretilemediğinde, ilgili göstergeler normale döndüğünde ve tekrarını önleyecek takip işi kaydedildiğinde kapatılır.')]),
('7. Sonuç ve Tartışma', '', ['LobbyTwoZero için hazırlanan gereksinim analizi, oyuncunun katalogdan oyun seçmesinden koleksiyonunu düzenlemesine, inceleme yazmasına ve birlikte oynayacak kişilerle iletişime geçmesine kadar uzanan akışları ortak bir ürün kapsamında tanımlamıştır. Kullanıcı senaryoları, kabul kriterleri, sistem modelleri ve ekran çizimleri aynı işlevleri farklı düzeylerde açıklar. Örneğin bir etkinliğe katılma işlemi, arayüzde bir kullanıcı adımı, etkinlik servisinde bir durum değişikliği ve test planında gözlenebilir bir kabul koşulu olarak ele alınır.', ('Servis sınırlarının tasarıma etkisi', 'Oyun ayrıntıları katalog alanında, oyuncunun koleksiyon kayıtları ve incelemeleri ise kendi servislerinde yönetilir. Bu ayrım her modülün kendi iş kurallarına göre geliştirilebilmesini sağlar. Bunun karşılığında oyun kimliği, kayıt görünürlüğü ve hata yanıtları için ortak sözleşmeler gerekir. Bir servis geç yanıt verdiğinde, diğer servislerdeki başarılı işlemlerin durumunu korumak ve kullanıcıya hangi adımın tamamlandığını göstermek tasarımın önemli bir parçasıdır.'), ('Veri kalitesi ve kişiselleştirme', 'Katalog ve donanım bilgilerinin kapsama düzeyi, arama sonuçlarının ve önerilerin niteliğini doğrudan etkiler. Harici sağlayıcıdan alınan bilginin güncelliği ve eşleşme doğruluğu izlenmelidir. Kullanıcının öneri onayı bulunsa bile geçerli veri sınırlıysa sonuç sayısı azalabilir. İsteğe bağlı bir kaynak erişilemezken yeterli veriyle devam etmek erişilebilirliği artırır. Açıklanan gerekçenin yalnızca hesaplamada kullanılan verilere dayanması ise sonucun anlaşılabilirliğini korur.'), ('Teslim ve kabul değerlendirmesi', 'Belgedeki modeller ve kabul kriterleri, uygulamanın karşılaştırılacağı tasarım temelini oluşturur. Öncelikli doğrulama, oyun keşfi ve koleksiyon, hesap ve gizlilik, mesajlaşma ve etkinlik katılımı gibi akışların baştan sona çalışmasını kapsar. Normal senaryolara ek olarak yetkisiz erişim, yinelenen istek, dış hizmet kesintisi ve yetersiz veri de değerlendirilir. Başarı ölçütlerine ulaşılıp ulaşılmadığı, ilgili sürümde kaydedilen test sonuçları ve ölçümler üzerinden belirlenir.'), ('Çalışmanın sınırları ve sonraki değerlendirme', 'Ekran çizimleri tasarım niyetini, test planı ise doğrulamanın nasıl yapılacağını gösterir. Canlı performans, dış kaynakların sürekliliği ve WCAG 2.2 AA uygunluğu uygulama üzerinde ayrı kanıt gerektirir. Teslim sonrasındaki bulgular, ilgili gereksinim ve kabul kriteriyle ilişkilendirilerek kapsam değişiklikleri ile uygulama kusurlarının takibi için kullanılabilir.')]),
('8. Mühendisliğin Zorlukları ve Problemleri', '', ['LobbyTwoZero’da bir kullanıcının tek ekrandan başlattığı işlem birden fazla servisi veya harici sağlayıcıyı ilgilendirebilir. Temel mühendislik sorunu, bu bağımlılıklar değiştiğinde kullanıcıya tutarlı bir sonuç göstermek ve her verinin hangi serviste yönetildiğini açık tutmaktır.', ('Servisler arası veri tutarlılığı', 'Koleksiyon kaydı, oyun ayrıntısı ve inceleme farklı servislerde tutulur. Kaynak oyun kaydı değiştiğinde diğer servislerin kullandığı ortak oyun kimliği ve görünürlük kuralları önem kazanır. Bir işlem sırasında ağ kesintisi veya zaman aşımı olursa, yanıt alınamaması kaydın oluşmadığını tek başına kanıtlamaz. Tekrarlanan isteklerin mükerrer kayıt oluşturmaması, olayların izlenmesi ve başarısız ara adımların tekrar denenebilmesi ayrı ayrı sınanmalıdır.'), ('Harici veri kaynakları ve normalleştirme', 'Oyun kataloglarında aynı oyunun sürüm, platform veya yayıncı kayıtları farklı biçimlerde bulunabilir. Kaynak kimliğini ortak oyun kimliğine dönüştürürken yanlış eşleşme, koleksiyon ve inceleme kayıtlarını yanlış oyun altında toplayabilir. Donanım ve performans bilgilerinde de model adı, ölçüm koşulu ve veri güncelliği karşılaştırmayı etkiler. Eksik alan ile gerçek bir olumsuz sonucun ayrımı korunmalıdır.'), ('Yetki, gizlilik ve durum geçişleri', 'Arayüzde bir düğmeyi gizlemek tek başına yetki kontrolünü karşılamaz. Profil gizliliği, konuşma üyeliği, etkinlik katılımı ve yetişkin içerik talebi, işlem yapan serviste değerlendirilmelidir. Katılım iptali, kontenjanın geri verilmesi ve tek hedef etkinliğe bağlı kısıtlama gibi ardışık sonuçlarda hem geçerli hem geçersiz durum geçişleri örneklenmelidir.'), ('Kısmi veriyle öneri üretimi', 'Kişiselleştirme, kullanıcının geçerli onayına ve uygun veri kaynaklarına bağlıdır. İsteğe bağlı kaynaklardan biri erişilemezse kalan izinli verinin yeterliliği incelenir. Zorunlu kaynak kullanılamadığında veya eldeki veri yetersiz olduğunda oyuncuya duruma uygun yanıt verilir. Açıklanan öneri gerekçesi yalnız kullanılan girdilere dayanır.'), ('Ölçülebilir kalite ve erişilebilirlik', 'Servis testlerinin başarılı olması, farklı cihazlarda ve yardımcı teknolojilerle son kullanıcı akışının tamamlandığını tek başına göstermez. Klavye odağı, dar ekran yerleşimi, tutarlı hata mesajı ve üst üste gelen bildirimler tarayıcı düzeyinde de incelenir. Tek bir teknik göstergeden genel kalite sonucu çıkarmak yerine bulgular ilgili kabul ölçütlerine bağlanır.')]),
('9. Referanslar','',[
 'Modelleme, rakip karşılaştırması ve proje eklerinde kullanılan başlıca kaynaklar aşağıda verilmiştir. Teknik entegrasyon belgeleri için Bölüm 1.5’e bakınız.',
 'Object Management Group. (2017). Unified Modeling Language, sürüm 2.5.1.',
 'Chen, P. P. (1976). The Entity-Relationship Model—Toward a Unified View of Data. ACM Transactions on Database Systems, 1(1), 9–36. DOI 10.1145/320434.320440.',
 'World Wide Web Consortium. (2024). Web Content Accessibility Guidelines (WCAG) 2.2.',
 ('Diyagramlarda kullanılan gösterimler','OMG UML 2.5.1, kullanım durumu, sınıf, sıralama ve durum diyagramlarının gösterim kaynağıdır. Peter P. Chen’in 1976 çalışması kavramsal ER gösteriminin kaynağıdır. Diyagramlardaki alan örnekleri, proje ekibinin servis gereksinimleri, API kataloğu ve mimari belgelerinden türetilmiştir.'),
 ('Rakip incelemesinde kullanılan ürün kaynakları','Backloggd’nin ürün tanıtımı kişisel oyun takibi ve koleksiyon kapsamını gösterir. RAWG’nin katalog ve API sayfaları oyun verisi ve keşif özelliklerini açıklar. GameTree’nin tanıtım ve başlangıç belgeleri Discord üzerinden oyuncu bulma ve grup koordinasyonu akışlarını açıklar. Bölüm 2’deki rakip karşılaştırması bu kaynaklara dayanır.'),
 ]),
('10. Ekler', 'Ek A. Kişisel Verilerin Korunması', ['Bu ek, 6698 sayılı Kişisel Verilerin Korunması Kanunu kapsamında proje için incelenecek başlıkları ve doğrulama örneklerini bir araya getirir. Üretimdeki veri işleme faaliyetleri, veri sorumlusu ve uygulanabilir hukuki dayanaklar ayrıca belirlenmelidir.', ('A.1. İşleme ilkeleri ve hukuki şartlar (m. 4–6)', 'Hesap, sosyal etkileşim ve donanım verisi için amaç, gerekli alanlar, işleme şartı, erişebilen roller ve saklama süresi ayrı ayrı belirlenir. Her işleme faaliyeti için ilgili hukuki şart değerlendirilir. Gerekli olduğu durumlarda açık rıza, aydınlatmadan ayrı yönetilir. Özel nitelikli veriler için m. 6 ayrıca değerlendirilir.'), ('A.2. Aydınlatma, haklar ve kayıtların yaşam döngüsü (m. 7, 10–11)', 'Veri toplama akışlarında veri sorumlusu, amaç, muhtemel aktarım, yöntem, hukuki sebep ve ilgili kişinin haklarına ilişkin bilgiye erişim sağlanır. Başvuru akışı erişim, düzeltme ve şartları varsa silme taleplerini destekleyecek şekilde tasarlanır. Saklama gerekçesi sona eren kayıtların ve kopyaların durumu kontrol edilir.'), ('A.3. Aktarım ve güvenlik (m. 8–9, 12)', 'E-posta hizmeti, harici kimlik ve katalog entegrasyonlarında üçüncü tarafa hangi verinin gittiği envanterde gösterilir. Yurt dışı aktarımı varsa m. 9 kapsamındaki geçerli aktarım mekanizması değerlendirilir. Yetki, kayıt koruma, erişim denetimi ve ihlal bildirim süreci uygulamaya alınmadan önce doğrulanır.'), ('Projede doğrulama', 'İki test hesabıyla özel profil alanlarına erişim, farklı rol yetkileri ve hesap silme akışı sınanır. Harici sağlayıcıya giden alanlar örnek kayıtlarla karşılaştırılır. Yaş doğrulaması için sonuç alanının saklandığı ve doğum tarihinin kalıcı kayıtlara yazılmadığı kontrol edilir.')]),
('Ek B. WCAG 2.2 Kuralları', '', ['WCAG 2.2, web içeriğine erişilebilirliği ölçmek için W3C tarafından yayımlanan standarttır. Dört ilke, gereksinimleri algılanabilirlik, kullanılabilirlik, anlaşılabilirlik ve sağlamlık açısından düzenler.', ('Algılanabilirlik', 'Görsellerin anlamlı metin alternatifleri bulunur. Başlık, liste ve form grupları semantik olarak işaretlenir. Oyun uyumluluğu veya etkinlik durumu renk dışında metinle de ifade edilir.'), ('Kullanılabilirlik', 'Temel işlemler klavyeyle tamamlanabilir. Oturum ve menü etkileşimlerinde odak sırası izlenir. Açılan iletişim kutusu kapatıldığında odak uygun denetime döner. Katalog filtreleri ve sohbet işlemleri fareye bağımlı kalmaz.'), ('Anlaşılabilirlik', 'Arayüz dili tanımlanır. Kayıt ve inceleme formları etiket, yönlendirme ve alanla ilişkilendirilmiş hata metni sunar. Profil, keşif ve koleksiyon sayfalarında ortak kontrollerin adları ve konumları tutarlı kullanılır.'), ('Sağlamlık', 'Denetimlerin erişilebilir adı, rolü ve durumu yardımcı teknolojilere aktarılır. Favoriye ekleme, mesaj gönderme veya filtre sonucu gibi durumlar görünür bildirimle ve gerektiğinde ekran okuyucuya uygun biçimde sunulur.'), ('Doğrulama kapsamı', 'Ana Sayfa, oturum açma, oyun keşfi, oyun detayı, profil, mesajlaşma ve etkinliğe katılım akışları temsilî test kapsamına alınır. Erişilebilirlik bulguları ilgili başarı ölçütü, ekran, tekrar adımları ve gözlenen sonuç ile kayda geçer.')]),
('Ek C. WCAG 2.2 AA Uygunluğu', '', ['AA uygunluğu için kapsam dahilindeki tam sayfalar ve uçtan uca süreçler uygulanabilir A ve AA başarı ölçütlerini karşılamalıdır. Aşağıdaki liste, LTZ için öncelikli bir test seçkisidir. Tam değerlendirmede W3C ölçüt listesi esas alınır.', ('1.4.3, 1.4.11 · Kontrast', 'Normal metin için en az 4,5:1, büyük metin için en az 3:1 ölçülür. İlgili arayüz öğelerinin sınırları ve anlam taşıyan grafikler için 3:1 ölçütü ve standarttaki istisnalar değerlendirilir. Test, açık ve koyu temalarda yapılır.'), ('1.4.4, 1.4.10 · Büyütme ve yeniden akış', 'Metin %200 büyütüldüğünde içerik ve işlev korunur. 320 CSS piksel genişlikte sayfa akışı sınanır. İki boyutlu yerleşim gerektiren içerik için standarttaki istisnalar uygulanır.'), ('2.4.7, 2.4.11 · Klavye odağı', 'Klavye odağı görünür olmalı ve sabit başlık, bildirim veya açılır katman tarafından tamamen örtülmemelidir. Katalog filtreleri ve gezinme menüleri Tab ile sınanır.'), ('2.5.7, 2.5.8 · Sürükleme ve hedef boyutu', 'Sürüklemenin gerekli olduğu işlevlerde, kriterin öngördüğü tek işaretçili alternatif değerlendirilir. Etkileşim hedeflerinde 24 × 24 CSS piksel eşiği, hedef aralığı ve ilgili istisnalar kontrol edilir.'), ('3.3.3, 3.3.8, 4.1.3 · Hata, kimlik doğrulama ve bildirim', 'Bilinen düzeltme önerileri uygun form hatalarında sunulur. Giriş akışında parola yöneticisi ve yapıştırma desteği kontrol edilir. Durum mesajları gereksiz odak değişikliği olmadan duyurulur.'), 'Bunlar kabul hedefleridir. Gerçek uygunluk, kapsamdaki sayfalar ve süreçler için belgelenmiş test sonucuyla değerlendirilir.']),
('Ek D. SOLID İlkeleri', '', ['SOLID, nesne yönelimli yazılım tasarımında değişikliklerin etkisini sınırlamak ve bileşen sözleşmelerini anlaşılır kılmak için kullanılan beş tasarım ilkesidir. Aşağıdaki örnekler proje için tasarım ve kod inceleme ölçütleri olarak verilmiştir.', ('S · Tek Sorumluluk', 'Bir bileşenin değişme nedenlerini aynı sorumlulukta topla. Örneğin mesaj gönderme kurallarını sohbet geçmişinin gösteriminden ayrı değerlendir.'), ('O · Açık/Kapalı', 'Yeni sağlayıcıları, mevcut akışın kararlı sözleşmesini koruyarak ekleyebil. Oyun üst verisi için sağlayıcıya özgü işlemleri ayrı uyarlayıcılarda tutmak bu yaklaşımı destekler.'), ('L · Liskov İkame', 'Aynı arayüzü uygulayan parçalar, çağıranın beklediği sözleşmeyi korumalıdır. Bir katalog uyarlayıcısı değiştirildiğinde bulunamayan oyun ve geçici hizmet kesintisi anlamları bozulmamalıdır.'), ('I · Arayüz Ayrımı', 'Çağırana ihtiyaç duyduğu işlemleri sun. Koleksiyondan oyun özeti alan bir bileşenin katalog yönetimi ve toplu içe aktarma işlemlerine bağımlı olması gerekmez.'), ('D · Bağımlılıkların Tersine Çevrilmesi', 'İş kuralları veri tabanı sürücüsüne veya harici sağlayıcı istemcisine doğrudan bağımlı olmak yerine amaca uygun sözleşmelere dayanır. Bu sayede testlerde gerçek dış servise bağlanmadan kural davranışı sınanabilir.')]),
('11. Biyografi','',[
 'Ekip üyeleri Doğuş Üniversitesi Yazılım Mühendisliği Bölümü kapsamında LobbyTwoZero projesini hazırlamıştır. Aşağıdaki kısa profiller, her üyenin projedeki çalışma alanlarını özetler.',
 ('Alper Temiz', 'Doğuş Üniversitesi Yazılım Mühendisliği öğrencisidir. Tam yığın web geliştirme, servis tasarımı ve yapay zekâ uygulamalarıyla ilgilenir. LobbyTwoZero’da proje takviminin ve ekip koordinasyonunun yanı sıra donanım, performans ve öneri servislerinden sorumludur. Çalışma alanı, oyunlara ilişkin donanım ve performans bilgilerinin kişiselleştirilmiş öneri akışlarına nasıl girdi sağladığını da kapsar.'),
 ('Nisa Camcı', 'Doğuş Üniversitesi Yazılım Mühendisliği öğrencisidir. Java ve Spring Boot ile arka uç geliştirme çalışmaları yürütür. Projede topluluk, içerik ve etkinlik alanlarından sorumludur. Arayüz testleri kapsamında form, buton ve geçiş davranışlarını inceler. Kullanıcıların gönderi, duyuru ve etkinliklerle etkileşimini hem servis kuralları hem de arayüz akışı açısından ele alır.'),
 ('Umut Yeşilyurt', 'Doğuş Üniversitesi Yazılım Mühendisliği öğrencisidir. Arka uç ve oyun geliştirmeyle ilgilenir. LobbyTwoZero’da sosyal ilişkiler, mesajlaşma ve oyun arkadaşı ilanlarının servis kapsamını yürütür. Dokümantasyon sorumluluğu kapsamında bu işlevlerin senaryolarını, tasarım kararlarını ve kullanım adımlarını ekip belgeleriyle ilişkilendirir.'),
 ('Hamza Taşbay', 'Doğuş Üniversitesi Yazılım Mühendisliği öğrencisidir. Kullanıcı odaklı web uygulamaları ve tam yığın geliştirme üzerine çalışır. Projede oyun kataloğu, kişisel koleksiyon ve inceleme servislerinden sorumludur. Arka uç testleri kapsamında katalog verilerinin koleksiyon ve inceleme akışlarıyla ilişkisini, erişim kurallarını ve servis sözleşmelerini doğrulamaya odaklanır.'),
 ('Kerem Kalyoncu', 'Doğuş Üniversitesi Yazılım Mühendisliği öğrencisidir. Veri odaklı uygulamalar ve web servisleriyle ilgilenir. LobbyTwoZero’da kimlik doğrulama, kullanıcı hesabı ve e-posta servislerinin sorumluluğunu üstlenir. Kayıt, oturum, hesap güvenliği ve kullanıcıya iletilen e-postaların servisler arası ilişkileri çalışma alanına girer.')])]
tables_new={
 'GANTT':(40,'İş paketlerine göre 12 haftalık önerilen takvim',['İş paketi','1–2','3–4','5–6','7–8','9–10','11–12'],[
 ['Gereksinim analizi','●','','','','',''],['Mimari ve modelleme','●','●','','','',''],['Servis ve arayüz geliştirme','','●','●','●','',''],['Entegrasyon','','','','●','●',''],['Kabul testleri ve teslim','','','','','●','●']]),
 'BUDGET':(41,'Örnek proje bütçesi',['Kalem','Varsayım','Tahmini tutar'],[
 ['Geliştirme ve test ekipmanı','Mevcut dizüstü bilgisayarlar','0 TL'],['Sürüm denetimi ve geliştirme araçları','Mevcut hesaplar ve açık kaynak araçlar','0 TL'],['Demo barındırma','3 ay × 750 TL','2.250 TL'],['Alan adı','1 yıllık planlama karşılığı','750 TL'],['Beklenmeyen gider payı','Barındırma ve alan adının %15’i','450 TL'],['Toplam','Emek maliyeti hariç','3.450 TL']]),
 'PHASE':(42,'Önerilen proje faz dağılımı',['Faz','Hafta','Çıkış ölçütü'],[
 ['Analiz','1–2','Gereksinimler ve kabul ölçütleri gözden geçirildi'],['Tasarım','3–4','Servis sınırları ve arayüz akışları tanımlandı'],['Geliştirme','4–8','Öncelikli akışlar ve veri sözleşmeleri tamamlandı'],['Entegrasyon ve test','7–11','Servis, tarayıcı ve erişilebilirlik kontrolleri kaydedildi'],['Teslim','11–12','Kabul bulguları kapatıldı ve teslim belgeleri hazırlandı']]),
 'OTHER':(43,'Riskler ve izleme göstergeleri',['Risk','İzleme ve önlem'],[
 ['Harici sağlayıcı kesintisi','Zaman aşımı ve hata kayıtları izlenir. Alternatif akış doğrulanır.'],['Birden çok serviste kısmi işlem','Yinelenen istek ve geri alma senaryoları sınanır.'],['Görünürlük ve yetki sızıntısı','Yetkisiz rol ve sahiplik senaryoları test edilir.'],['Sayfa ve şekil eşleşmesinin bozulması','PDF tesliminden önce indeksler yeniden denetlenir.']]),
 'TEST':(44,'Kabul testi örnekleri',['Kapsam','Senaryo ve beklenen sonuç'],[
 ['Kimlik ve profil','Geçerli giriş tamamlanır. Yetkisiz hesap değişikliği reddedilir.'],['Oyun keşfi','Filtre seçilen platformu döndürür. Koleksiyon kaydı tekil kalır.'],['Topluluk ve etkinlik','Yetkisiz içerik görünmez. Katılım ve iptal kontenjanı tutarlı günceller.'],['Öneri','Onay geri çekilince sonuç kaydedilmez. İsteğe bağlı veri eksikliğinde yeterlilik denetlenir.'],['Erişilebilirlik','Odak sırası, etiketler, kontrast ve %200 yakınlaştırma doğrulanır.']])}
intro=[('ÖNSÖZ', 'LobbyTwoZero, Doğuş Üniversitesi Yazılım Mühendisliği Bölümünün YM 491 Araştırma Projesi kapsamında geliştirilmiştir. Çalışmanın çıkış noktası, bir oyuncunun oyun seçerken aynı anda katalog bilgilerine, diğer oyuncuların deneyimlerine, donanım gereksinimlerine ve birlikte oynayabileceği kişilere ihtiyaç duymasıdır. Bu ihtiyaçlar çoğu zaman farklı uygulamalarda karşılanır. LobbyTwoZero, oyun keşfinden topluluk etkileşimine uzanan bu adımları tek bir web deneyiminde birleştirmeyi amaçlar.', 'Bu belgeyi hazırlarken önce oyuncuların ve platformu yöneten aktörlerin ihtiyaçlarını senaryolar üzerinden tanımladık. Ardından bunları işlevsel gereksinimlere, kalite beklentilerine ve doğrulanabilir kabul ölçütlerine dönüştürdük. Kullanım durumu ve arayüz çizimleri, kullanıcının gördüğü akışları açıklar. Nesne, dinamik ve varlık–ilişki modelleri ise bu akışların servisler arasında nasıl karşılandığını ve verinin hangi alanda yönetildiğini gösterir. Böylece aynı gereksinimi ürün kapsamı, sistem tasarımı ve test beklentisi açısından izlemek mümkün olur.', 'Proje boyunca oyun kataloğu ile kişisel koleksiyonun, topluluk içeriği ile özel mesajlaşmanın ve kullanıcı hesabı ile harici sağlayıcı kayıtlarının sınırlarını birlikte değerlendirdik. Ekip üyeleri kendi servis alanlarında çalışırken ortak terimleri, veri sözleşmelerini ve kullanıcıya yansıyan davranışları birlikte gözden geçirdi. Bu çalışma, servisler ayrı geliştirildiğinde bile uçtan uca deneyimin ortak tasarım ve doğrulama gerektirdiğini göstermiştir.', 'Rehberliği ve değerlendirmeleri için başta danışmanımız Dr. Öğr. Üyesi Mustafa Zahid Gürbüz’e, ardından projede sorumluluk üstlenen ekip üyelerimize teşekkür ederiz.'), ('ÖZET', 'LobbyTwoZero, oyuncuların oyun keşfini, kişisel oyun arşivlerini ve sosyal etkileşimlerini ortak bir web arayüzünde yönetmesini amaçlayan bir yazılım projesidir. Oyun katalogları, incelemeler ve oyuncu topluluklarının ayrı hizmetlere dağılması, bir oyunu araştırmayı, donanım uygunluğunu değerlendirmeyi ve birlikte oynayacak kişileri bulmayı zorlaştırır. Proje, bu görevler arasındaki geçişi azaltmayı ve oyun odaklı işlemleri ortak bir kullanıcı hesabıyla erişilebilir kılmayı hedefler.', 'Belge, kapsamı kullanıcı senaryoları üzerinden tanımlar ve senaryoları işlevsel gereksinimler, kalite gereksinimleri ve kabul ölçütleriyle ilişkilendirir. Oyun arama ve filtreleme, koleksiyon ve inceleme yönetimi, oyuncu ilanları, mesajlaşma, topluluk, etkinlik, donanım profili, performans ve kişiselleştirilmiş öneriler başlıca çalışma alanlarıdır. Kullanım durumu, nesne, sıralama, durum ve varlık–ilişki modelleri ile arayüz çizimleri, bu işlevlerin farklı düzeylerdeki tasarımını açıklar.', 'Mimari, her servisin kendi iş alanına ve verisine sahip olduğu bir mikroservis yaklaşımına dayanır. Harici katalog ve kimlik hizmetleri tanımlı entegrasyonlar üzerinden kullanılır. Yetkilendirme, profil görünürlüğü ve kullanıcı onayı, ilgili işlemin kabul koşulları arasında değerlendirilir. Hazırlanan test planı, temel kullanıcı akışlarının yanı sıra yetersiz veri, yetkisiz erişim ve dış hizmet kesintisi gibi durumları da kapsar. Çalışmanın çıktısı, geliştirme, entegrasyon ve kabul değerlendirmelerinde kullanılabilecek izlenebilir bir gereksinim ve tasarım temelidir.', 'Anahtar kelimeler — oyun keşfi, gereksinim analizi, mikroservis, oyuncu topluluğu, kişiselleştirilmiş öneri'), ('SUMMARY', 'LobbyTwoZero is a software project designed to help players manage game discovery, personal game collections, and social interactions through a shared web interface. Game catalogs, reviews, and player communities are spread across separate services, which makes it harder to research a game, assess hardware compatibility, and find people to play with. The project aims to reduce the need to switch between these services and to make game-related activities accessible through a common user account.', 'The document defines the scope through user scenarios and links these scenarios to functional requirements, quality requirements, and acceptance criteria. The main areas include game search and filtering, collection and review management, player listings, messaging, community features, events, hardware profiles, performance, and personalized recommendations. Use case, object, sequence, state, and entity–relationship models, together with interface drawings, describe these features at different levels of design.', 'The architecture follows a microservice approach in which each service owns its business domain and data. External catalog and identity services are accessed through defined integrations. Authorization, profile visibility, and user consent are evaluated as acceptance conditions for the relevant operations. The test plan covers core user flows as well as insufficient data, unauthorized access, and external service outages. The outcome of this work is a traceable requirements and design baseline for development, integration, and acceptance evaluation.', 'Keywords — game discovery, requirements analysis, microservices, player community, personalized recommendation')]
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
 ['5. Proje Yönetimi','5. Giriş','5.1. Gantt Şeması'],['5.2. Proje Bütçesi'],
 ['5.3. Proje Faz Dağılımı','5.4. Diğer Tablolar'],
 ['6. Projeye Özgü İçerik','6.1. Giriş','6.2. Erişilebilirlik'],
 ['6.3. Kullanım Kılavuzu'],['6.4. Test Planı'],['6.5. Bakım Planı'],
 ['7. Sonuç ve Tartışma'],['8. Mühendisliğin Zorlukları ve Problemleri'],
 ['9. Referanslar'],['10. Ekler','Ek A. Kişisel Verilerin Korunması'],['Ek B. WCAG 2.2 Kuralları'],['Ek C. WCAG 2.2 AA Uygunluğu'],['Ek D. SOLID İlkeleri'],['11. Biyografi']]) for s in ss]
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
 n=end_start+({'GANTT':0,'BUDGET':1,'PHASE':2,'OTHER':2,'TEST':5}[key])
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
  n=num0+j;filepage();y=708
  if head:
   title(head);y=676
  for s,target in rows[j*step:(j+1)*step]:
   f='B' if head.startswith('İÇİNDEKİLER') and re.match(r'^\d+\.\s+[A-ZÖÜŞİÇĞ]',s) else 'T'
   size=min(10.6,410/fm.stringWidth(s,f,1));wr(s,79.2,y,size,f)
   x=81.2+fm.stringWidth(s,f,size)
   c.setStrokeColor(rule);c.setLineWidth(.36);c.setDash(1,2);c.line(x,y+1,515,y+1);c.setDash()
   c.setFont('T',10.6);c.setFillColor(ink);c.drawRightString(532.8,y,str(target))
   links.append((n,target,(78,y-3,535,y+11)));y-=19.5
  pn(n);leaf(n)
idx(toc,['İÇİNDEKİLER',''],28,5)
assert len(toc)<=56,len(toc)
idx([(f'Şekil {i}. {s}',n) for i,s,n in fig],['ŞEKİL LİSTESİ']+['']*3,28,7)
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
def gantt(n):
 filepage(842,595)
 wr('5. Proje Yönetimi',58,554,17,'B')
 wr('5. Giriş',58,528,12,'B')
 para('Bu bölüm çalışma takvimini, örnek maliyet çerçevesini ve fazların teslim ölçütlerini sunar. Çizelge proje başlangıcına göre numaralandırılmış haftaları ve paralel yürütülebilecek çalışmaları gösterir. Takvim ve bütçe, planlama tahminidir.',58,509,726,10.5,14)
 wr('5.1. Gantt Şeması',58,471,12,'B')
 wr('Tablo 40. İş paketlerine göre 12 haftalık önerilen takvim',58,452,10,'B')
 tasks=[
 ('Paydaş ihtiyaçları ve kullanıcı senaryoları',1,1),('Gereksinimler ve kabul ölçütleri',1,2),
 ('Servis sınırları ve veri sahipliği',2,3),('UML ve Chen ER modelleri',2,4),('Gezinme ve arayüz tasarımı',3,4),
 ('Kimlik ve oyun kataloğu servisleri',4,6),('Koleksiyon, inceleme ve sosyal akışlar',5,7),
 ('Topluluk, etkinlik ve donanım akışları',6,8),('Web arayüzü ve servis bağlantıları',5,8),
 ('Servisler arası entegrasyon ve örnek veri',7,10),('İşlevsel, olumsuz ve uçtan uca testler',9,10),
 ('Erişilebilirlik ve regresyon kontrolleri',10,11),('Belge, kabul ve teslim hazırlığı',11,12)]
 x0,y=58,438
 name_w,week_w,rh=282,37,20
 c.setStrokeColor(rule);c.setLineWidth(.4);c.setFillColor(pale)
 c.rect(x0,y-rh,name_w,rh,stroke=1,fill=1)
 wr('İş paketi / hafta',x0+8,y-14,10,'B')
 for week in range(1,13):
  x=x0+name_w+(week-1)*week_w
  c.setFillColor(pale);c.rect(x,y-rh,week_w,rh,stroke=1,fill=1)
  wr(str(week),x+week_w/2-(3 if week<10 else 5),y-14,10,'B')
 y-=rh
 for k,(label,start,end) in enumerate(tasks):
  fill=white if k%2 else HexColor('#f7f9fa')
  c.setFillColor(fill);c.rect(x0,y-rh,name_w,rh,stroke=1,fill=1)
  wr(label,x0+8,y-14,10)
  for week in range(1,13):
   x=x0+name_w+(week-1)*week_w
   c.setFillColor(fill);c.rect(x,y-rh,week_w,rh,stroke=1,fill=1)
  c.setFillColor(blue)
  c.roundRect(x0+name_w+(start-1)*week_w+3,y-rh+5,(end-start+1)*week_w-6,rh-10,3,stroke=0,fill=1)
  y-=rh
 wr('Kontrol noktaları',58,133,11,'B')
 para('2. hafta: gereksinimlerin gözden geçirilmesi. 4. hafta: mimari ve arayüz tasarımının tamamlanması. 8. hafta: öncelikli işlevlerin entegrasyona hazır olması. 10. hafta: kabul öncesi testlerin değerlendirilmesi. 12. hafta: teslim.',58,115,726,10.5,14)
 pn(n);leaf(n)
links_by_head={'9. Referanslar': [('OMG / UML 2.5.1', 'https://www.omg.org/spec/UML/2.5.1/'), ('Peter P. Chen / ER makalesi bibliyografik kaydı', 'https://dblp.org/rec/journals/tods/Chen76.html'), ('Backloggd / About', 'https://backloggd.com/about'), ('RAWG / Oyun kataloğu', 'https://rawg.io/games'), ('RAWG / Resmî API belgesi', 'https://rawg.io/apidocs'), ('GameTree / LFG Bot tanıtımı', 'https://gametree.me/docs/lfg-bot-introduction/'), ('GameTree / Başlangıç kılavuzu', 'https://gametree.me/docs/quick-start/'), ('W3C / WCAG 2.2', 'https://www.w3.org/TR/WCAG22/')], '10. Ekler': [('KVKK / Kanun hakkında sıkça sorulan sorular', 'https://www.kvkk.gov.tr/SharedFolderServer/CMSFiles/c148901d-cd7f-43ff-ae9a-978fb78fb43c.pdf'), ('KVKK / Kişisel verilerin işlenme şartları', 'https://www.kvkk.gov.tr/Icerik/2050/Kisisel-Veriler'), ('KVKK / 6698 sayılı Kanun değişikliklerine ilişkin duyuru', 'https://www.kvkk.gov.tr/Icerik/7834/6698-Sayili-Kisisel-Verilerin-Korunmasi-Kanununda-Yapilan-Degisiklikler-Hakkinda-Kamuoyu-Duyurusu')], 'Ek B. WCAG 2.2 Kuralları': [('W3C / WCAG 2.2 standardı', 'https://www.w3.org/TR/WCAG22/')], 'Ek C. WCAG 2.2 AA Uygunluğu': [('W3C / Uygunluk gereksinimleri', 'https://www.w3.org/TR/WCAG22/#conformance-reqs'), ('W3C / Ölçütlere göre hızlı başvuru', 'https://www.w3.org/WAI/WCAG22/quickref/')], 'Ek D. SOLID İlkeleri': [('Robert C. Martin / Solid Relevance', 'https://blog.cleancoder.com/uncle-bob/2020/10/18/Solid-Relevance.html'), ('University of Toronto / CSC207, bölüm 8', 'https://www.cs.toronto.edu/~wei/assets/pdf/CSC207.pdf#page=17')]}
def biography(n,head,sections):
 filepage();title(head)
 y=para(sections[0],79.2,674,453,10.5,14)-16
 poster=Image.open(dsk/'LobbyTwoZero-Tanitim-Posteri-50x70cm-Light.png').convert('RGB')
 bounds={
  'Alper Temiz':(274,3340,437,3504),
  'Hamza Taşbay':(767,3340,932,3504),
  'Kerem Kalyoncu':(1260,3340,1425,3504),
  'Nisa Camcı':(1754,3340,1919,3504),
  'Umut Yeşilyurt':(2248,3340,2413,3504)}
 for j,(name,bio) in enumerate(sections[1:]):
  left,top,right,bottom=bounds[name]
  im=poster.crop((round(left*poster.width/2688),round(top*poster.height/3763),round(right*poster.width/2688),round(bottom*poster.height/3763)))
  c.drawImage(ImageReader(im),79.2,y-77,77,77,mask='auto',preserveAspectRatio=True,anchor='c')
  wr(name,171.2,y-11,12,'B')
  bottom_y=para(bio,171.2,y-30,361.6,10.5,13.5)
  cut=min(y-92,bottom_y-4)
  if j<len(bounds)-1:
   c.setLineWidth(.35);c.setStrokeColor(rule);c.line(79.2,cut,532.8,cut)
  y=cut-13
 assert y>46,y
 pn(n);leaf(n)
for j,(head,sub,sections) in enumerate(tail):
 n=end_start+j
 if head=='11. Biyografi':
  biography(n,head,sections)
  continue
 if sections==['GANTT']:
  gantt(n)
  continue
 filepage();title(head);y=674
 if sub:wr(sub,79.2,y,12,'B');y-=23
 for item in sections:
  if isinstance(item,str):y=para(item,79.2,y)-12
  else:
   label,payload=item
   if label and label!=head:wr(label,79.2,y,12,'B');y-=18
   if payload in tables_new:y=small_table(payload,y)
   else:y=para(payload,79.2,y,453,10.5 if head=='11. Biyografi' else 11,14.0 if head=='11. Biyografi' else 15.5)-12
 if head in links_by_head:
  wr('Kaynak bağlantıları',79.2,y,11,'B')
  y-=18
  for label,url in links_by_head[head]:
   wr(label,79.2,y,10,'T',blue)
   c.linkURL(url,(79.2,y-2,79.2+fm.stringWidth(label,'T',10),y+10),relative=0)
   y-=15
 assert y>=45,(head,y)
 pn(n);leaf(n)
for n,target,box in links:w.add_annotation(n-1,Link(rect=box,target_page_index=target-1))
assert len(w.pages)==end_start+len(tail)-1
out=Path('output/pdf');out.mkdir(parents=True,exist_ok=True)
dest=out/'LTZ-Gereksinim-Dokumani-Nihai.pdf'
w.write(dest)
print(dest,len(w.pages),len(toc))

