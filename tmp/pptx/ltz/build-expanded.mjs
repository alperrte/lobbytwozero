import fs from "node:fs/promises";
import path from "node:path";
import {pathToFileURL} from "node:url";
const root=process.cwd(), dir=path.join(root,'tmp','pptx','ltz');
const lib=path.join(process.env.USERPROFILE,'.cache','codex-runtimes','codex-primary-runtime','dependencies','node','node_modules','@oai','artifact-tool');
const pkg=JSON.parse(await fs.readFile(path.join(lib,'package.json'),'utf8'));
const exp=pkg.exports['.']; const entry=typeof exp==='string'?exp:(exp.import??exp.default);
const {Presentation,PresentationFile}=await import(pathToFileURL(path.join(lib,entry)).href);
const W=1280,H=720;
const deck=Presentation.create({slideSize:{width:W,height:H}});
const C={bg:'#101017',deep:'#0C0C11',white:'#F4F3F1',muted:'#B9BAC7',weak:'#888B9D',pink:'#FF3989',red:'#E91B42',line:'#343442',panel:'#191924',wash:'#222330'};
const none={style:'solid',fill:'none',width:0};
const assets={};
async function pic(s,k,x,y,w,h,fit='contain',alt=''){
 if(!assets[k])assets[k]=await fs.readFile(path.join(dir,k+'.png'));
 let b=assets[k];
 return s.images.add({blob:b.buffer.slice(b.byteOffset,b.byteOffset+b.byteLength),contentType:'image/png',alt,fit,position:{left:x,top:y,width:w,height:h}});
}
function slab(s,x,y,w,h,fill=C.panel,name='Renk alanı'){
 return s.shapes.add({name,geometry:'rect',position:{left:x,top:y,width:w,height:h},fill,line:none});
}
function txt(s,t,x,y,w,h,size=20,opt={}){
 if(x<0||y<0||x+w>W||y+h>H)throw new Error(t);
 const box=s.shapes.add({name:opt.name??t.split('\n')[0],geometry:'textbox',position:{left:x,top:y,width:w,height:h},fill:'none',line:none});
 box.text=t; box.text.style={typeface:'Arial',fontSize:size+'pt',bold:!!opt.bold,color:opt.color??C.white,alignment:opt.align??'left',verticalAlignment:'top',wrap:opt.wrap??'square',autoFit:'none',insets:0}; return box;
}
let count=0;
function page(notes){
 const s=deck.slides.add();s.background.fill=C.bg;
 s.speakerNotes.text=notes;
 count++;return s;
}
async function foot(s){
 slab(s,62,659,1156,1,C.line);
 await pic(s,'logo',62,674,50,16,'contain','LTZ logosu');
 txt(s,String(count).padStart(2,'0'),1166,674,52,20,10,{align:'right',color:C.muted});
}
async function regular(title,sub,notes){
 const s=page(notes);
 slab(s,62,66,6,48,C.pink);
 txt(s,title,83,61,1128,62,34,{bold:true,name:'Title'});
 if(sub)txt(s,sub,85,135,1120,44,17,{color:C.muted,name:'Subtitle'});
 await foot(s);
 return s;
}
function item(s,title,desc,x,y,w,sz=20){
 txt(s,title,x,y,w,40,sz,{bold:true});
 txt(s,desc,x,y+45,w,80,17,{color:C.muted});
}
function rule(s,x,y,w){slab(s,x,y,w,1,C.line);}
function arrow(s,x,y,w=35){
 txt(s,'→',x,y,w,40,22,{color:C.pink,align:'center',bold:true});
}
const howToPresent=["Başlarken proje adını, ders bağlamını ve danışmanı kısaca anın. İlk 20 saniyede oyuncunun neden katalog, arşiv ve ekip bulma arasında geçiş yaptığını anlatın. Teknik yığını henüz saymayın. Bir sonraki slayda geçerken sunumun ürün, tasarım ve doğrulama başlıklarını izleyeceğini söyleyin.","Rakipleri güçlü oldukları kullanım alanıyla anın. Tablodaki kapsamı ürünlerin güncel belgelerine dayanan bir karşılaştırma olarak sunun. Rakiplerin belirtilmeyen işlevlere sahip olmadığı sonucu çıkarılmamalı. LTZ’nin üç işi aynı oyun etrafında birleştirmesine odaklanın.","Görseller, posterden alınmış örnek katalog başlıklarıdır. Üç oyunu tek tek uzun anlatmak yerine oyun sayfasının kullanıcıyı ayrıntı, inceleme ve koleksiyona taşıdığını belirtin. Oyunun projeye ait olduğunu veya lisanslı oyun dağıtımı yapıldığını ima etmeyin.","Akışı soldan sağa tek bir kullanıcı örneğiyle anlatın. İlk olarak filtreyi seçtirin, ardından ayrıntı ve koleksiyona geçin, en son takım ilanını bağlayın. İlan açma ve mesajlaşmanın oturum ve erişim koşullarına tabi olduğunu ekleyin.","Sol ekranda filtre alanını, sağda oyun ayrıntısını işaretleyin. İki ekran arasındaki geçişi söyleyin. Sunum ekranları dokümandaki ekran tasarımlarıdır. Canlı demoya geçecekseniz bir oyun ve bir filtre seçisini önceden hazırlayın.","Öneri ile donanım bilgisini ilişkilendirirken kesin FPS garantisi veya canlı ölçüm sonucu iddia etmeyin. Önce izin, sonra veri ve sonuç gerekçesi sırasıyla konuşun. Bu ekrandan sonra aynı davranışı sıralama diyagramıyla açacağınızı belirtin.","Sol taraftaki ilanı oyun, platform, rol ve zaman bilgisiyle örnekleyin. Sağda ekip iletişimini gösterin. Herkesin her sohbete erişemeyeceğini, sohbet üyeliği ve erişim kurallarının kontrol edildiğini söyleyin. Mesajlaşma ile etkinlik katılımını ayrı işlevler olarak sunun.","Soldan sağa web, gateway, servis ve veri katmanını anlatın. Gateway’in 17 iş servisine dahil olmadığını belirtin. Jüri veritabanı sorarsa servis sınırından örnek verin: oyun kataloğu ile kullanıcının koleksiyonu ayrı sahiplerde, veri alışverişi sözleşme üzerinden.","17 servis adını tek tek okumayın. Oyun, sosyal ve kimlik gruplarından birer örnek seçin. Admin ve bildirim ortak servislerdir. Bu slayttan Hesap ER’ye geçerken, servis grubunun hangi iş alanını kapsadığını ve ER modelinin hesabın veri ilişkilerini göstereceğini söyleyin.","Bir etkinlik ayrıntısından başlayın. Kontenjan uygunsa kabul dalını, doluysa ret dalını anlatın. Jüri yarış durumu sorarsa iki isteğin son kontenjanı aynı anda alması senaryosunu kabul testine bağlayın. Bu görsel bir kabul akışı özetidir.","Test araçlarının isimleri yerine her katmanın neyi bulduğunu açıklayın. Örneğin servis testi mükerrer kayıt riskini, tarayıcı testi ise girişten koleksiyona kullanıcı akışını inceler. Bu slayt araç ve test planını gösterir. Doğrulanmamış geçiş yüzdesi veya tüm testlerin geçtiği iddiasını kullanmayın.","Çizelgedeki haftaların göreli, planın öneri olduğunu ilk cümlede belirtin. Analiz ve tasarımın geliştirmeden önce başlamasını ve entegrasyonun geliştirme sonuyla çakışmasını açıklayın. Kesin gerçekleşen tarih veya harcama sorulursa proje kayıtlarına başvurun.","Her ismi ve servis alanını kısaca söyleyin. Ekip tarafından anlatılıyorsa her üye, sorumlu olduğu akıştan bir somut örnek verebilir. Grup sorumluluklarını canlı uygulamadaki tüm işlevlerin bitmiş olmasıyla eşitlemeyin.","Sayıları açıklarken 109 şeklin 59 ana diyagram ve 50 ekran çiziminden oluştuğunu belirtin. Sekiz sıralama modeli 59 ana diyagramın içindedir. Ölçülen kanıt ile tasarım hedefi ayrımını canlı performans veya erişilebilirlik örneğiyle kapatın.","Sunumu bir cümleyle kapatın: Oyuncu aynı oyun bağlamında keşiften koleksiyona ve takım bulmaya geçebilir. QR kod proje deposuna yönelir. Soru gelirse önce kısa cevap verin, sonra PDF’deki ilgili diyagram veya gereksinimi açın. Demo istenirse hazırlanan test hesabı ve örnek akışla ilerleyin."];
function enrich(i){const s=deck.slides.items.at(-1);s.speakerNotes.append('\n\nJüriye anlatım:\n'+howToPresent[i-1]);}
const doc='Kaynak: LTZ Gereksinim Analiz Belgesi, nihai 182 sayfalık sürüm.';
const poster='Görsel kaynağı: LobbyTwoZero Tanıtım Posteri, koyu sürüm.';
const repo='Proje deposu: https://github.com/alperrte/lobbytwozero';

function rowList(s,rows,opts={}){
 const x=opts.x??84, y=opts.y??202, dy=opts.dy??93, w=opts.w??1110, label=opts.label??285;
 rows.forEach(([a,b],i)=>{
  const yy=y+i*dy;rule(s,x,yy,w);
  txt(s,a,x,yy+12,label-15,dy-13,19,{bold:true,color:i===0?C.white:C.white});
  txt(s,b,x+label,yy+13,w-label,dy-14,17,{color:C.muted});
 });
}
function credit(s,label){
 txt(s,label,85,615,1130,27,12,{color:C.muted});
}
async function evidence(title,sub,key,alt,highlights,note,source){
 let s=await regular(title,sub,note);
 slab(s,83,194,750,405,'#FCFCFC');
 await pic(s,key,92,202,732,389,'contain',alt);
 for(let i=0;i<highlights.length;i++){
  const [a,b]=highlights[i],y=205+i*129;
  rule(s,862,y,320);
  txt(s,a,862,y+10,348,39,17,{bold:true,color:C.pink});
  txt(s,b,862,y+48,348,75,15,{color:C.muted});
 }
 credit(s,source);
}
async function detailed(title,sub,rows,notes,dy=101){
 let s=await regular(title,sub,notes);
 rowList(s,rows,{dy});
}
const extra={
 1:async()=>{
  await detailed('Sunumun akışı','Ürün ihtiyacından tasarıma, servis davranışına ve kabul ölçütlerine ilerliyoruz.',[
   ['Ürün ve kullanıcı','Oyun keşfi, koleksiyon, topluluk ve takım bulma. Katalog ve arayüz örnekleriyle kullanıcı deneyimini göstereceğiz.'],
   ['Üç model örneği','Kullanım durumu ile aktör ve hedefi, ER ile verinin yapısını, sıralama diyagramı ile çağrıların zaman içindeki sırasını inceleyeceğiz.'],
   ['Mimari ve doğrulama','Servis sınırları, güvenlik, erişilebilirlik, test, bakım ve çalışma planını jüriye sunacağız.']
  ],'Jüriye anlatım: İlk cümlede problemi söyleyin. Üç diyagramın üç farklı soruya yanıt verdiğini belirtin: Kim ne yapar, hangi veri tutulur, işlem hangi sırada ilerler? Slaytı madde madde okumayın. Akış önerisi: ürün 4–5 dk, modeller ve mimari 8–10 dk, test/plan ve kapanış 5–7 dk. Süre azalırsa yakın planlardan yalnızca birini kullanın.');
 },
 3:async()=>{
  await detailed('Kapsam · Oyuncular, üreticiler ve yöneticiler','Her aktörün ekranda gördüğü seçenekler, erişim kurallarına göre değişir.',[
   ['Misafir ve oyuncu','Misafir katalog ve herkese açık içerikleri inceler. Kayıtlı oyuncu kişisel koleksiyon, inceleme, ilan, mesajlaşma ve etkinlik katılımı işlemlerine geçer.'],
   ['Geliştirici ve üretici','Yetkili geliştirici oyun için güncelleme bilgisi yayımlayabilir. İçerik üreticisi haber ve rehber gibi içerikler hazırlar.'],
   ['Moderatör ve yönetici','Raporları değerlendirme, içerik görünürlüğünü yönetme ve sistem işlemleri ayrı yetki kapsamıyla ele alınır.']
  ],doc+' Bölüm 2, 3.4.1 ve kullanım durumu modelleri. Jüriye anlatım: Önce misafirden kayıtlı oyuncuya geçişi örnekleyin. Üretici ve moderatör rolleri için birer cümle yeterli. Uygulamada anlık olarak gösterebildiğiniz akışları demo, dokümandaki diğerlerini gereksinim kapsamı olarak tanıtın.');
 },
 4:async()=>{
  await evidence('Kullanım durumu · Kimlik ve oturum','Sistem sınırı içinde aktörlerin gerçekleştirebildiği işlemler gösteriliyor.','diagram-uc','Şekil 1, kimlik ve oturum UML kullanım durumu',
  [['Misafir ve oyuncu','Misafir kayıt olabilir veya giriş yapabilir. Kayıtlı oyuncu oturumunu ve hesabını yönetir.'],['Zorunlu alt akış','Kayıtta e-posta, hesap silmede kimlik yeniden doğrulanır.'],['Koşullu ek akış','Gerekli durumda girişe ikinci doğrulama adımı eklenir.']],
  doc+' Şekil 1, s. 57. Jüriye anlatım: Önce sol taraftaki iki aktörü ve kutunun sistem sınırı olduğunu gösterin. Ardından kayıt ol ovalinden e-posta koduna giden include okunu takip edin. Giriş yap ovaline yönelen extend okunun iki faktörlü doğrulamayı koşullu olarak eklediğini vurgulayın. Aktör denince kişi ve dış sağlayıcının ikisinin de gösterilebildiğini belirtin. Burada adımlar arası zaman sırası anlatılmıyor.',
  'Nihai gereksinim PDF’si · Şekil 1 · Sayfa 57');
  await detailed('Kimlik akışındaki zorunlu ve koşullu adımlar','Kullanım durumu diyagramını kabul senaryolarına çevirebiliriz.',[
   ['E-posta ile kayıt','Misafir kayıt talebini başlatır. Doğrulama e-postası gönderilir ve altı haneli kod doğrulama akışı tamamlanır.'],
   ['Oturum açma','Geçerli kimlik bilgileriyle giriş yapılır. İki faktörlü doğrulama gereken durumda ek adım tamamlanır.'],
   ['Hesap silme','Kayıtlı oyuncu silme işlemini başlatır. Yeniden kimlik doğrulama, hassas işlemin hesabın sahibi tarafından başlatıldığını denetler.'],
   ['Kabul örnekleri','Geçersiz kodla doğrulama yapılmaması, yetkisiz işleme izin verilmemesi ve koşullu doğrulamanın doğru akışta istenmesi sınanır.']
  ],doc+' Şekil 1, s. 57 ve kimlik gereksinimleri. Jüriye anlatım: Zorunlu adımı include, koşullu ek davranışı extend ile açıklayın. Her akış için bir olumlu ve bir olumsuz örnek verin. İki faktör her girişte zorunluymuş gibi anlatmayın. Dış kimlik sağlayıcı ayrıntılarını ancak sorulursa proje dokümanındaki kimlik akışına bağlayın.',96);
 },
 6:async()=>{
  await evidence('Sıralama diyagramı · Kişiselleştirilmiş öneriler','Şekil 35, bir öneri isteğinin altı yaşam çizgisinde nasıl işlendiğini gösteriyor.','diagram-seq','Şekil 35, kişiselleştirilmiş öneriler UML sıralama diyagramı',
  [['Onayı denetle','Kullanıcı onayı yoksa kişiselleştirme akışı burada durur.'],['Adayları değerlendir','İzinli tercih, koleksiyon ve puan bilgileri kullanılabilir.'],['Onayı yeniden denetle','Onay geri çekilmişse sonuç kaydedilmez.']],
  doc+' Şekil 35, s. 91 ve UC-15. Jüriye anlatım: Bu slayt diyagramın tamamını gösterir. Küçük metni tek tek okumayın. Yukarıdan aşağı zaman sırasını, dikey yaşam çizgilerini ve üç karar noktasını işaret edin. Mesaj ayrıntısı için sonraki iki yakın planı kullanın. Alt ve opt bölümlerini alternatif ve isteğe bağlı yollar olarak açıklayın.',
  'Nihai gereksinim PDF’si · Şekil 35 · Sayfa 91');
  await evidence('Sıralama yakın planı · İzin ve aday seçimi','Kullanıcı onayı, kişisel verileri alan çağrılardan önce kontrol edilir.','seq-consent','Şekil 35 üst kesiti, onay denetimi ve aday çağrıları',
  [['Onay yoksa','Kişiselleştirme talebi reddedilir.'],['Aday kaynakları','Tercihler, koleksiyon bilgileri ve oyun adayları ayrı servislerden gelir.'],['İsteğe bağlı kaynak','Kaynağa ulaşılamazsa eldeki izinli verinin yeterliliği değerlendirilir.']],
  doc+' Şekil 35, s. 91. Jüriye anlatım: Oyuncunun öneri isteğiyle başlayın ve recommendation-service’ten user-service’e giden onay sorgusunu gösterin. İsteğe bağlı veri eksikliği ile zorunlu kaynak hatasını ayırın. Yeterli izinli veri varsa devam edildiğini söyleyin. Başarılı ve olumsuz senaryoyu karşılaştırın.',
  'Şekil 35’ten yakın plan · Onay ve veri toplama');
  await evidence('Sıralama yakın planı · Sonuç ve onayın geri alınması','Sonuç kaydedilmeden hemen önce geçerli onay bir kez daha kontrol edilir.','seq-result','Şekil 35 alt kesiti, yeniden onay ve sonuç dalları',
  [['Kaydet ve döndür','Onay sürüyorsa ve veri yeterliyse sıralı öneri veya boş liste dönebilir.'],['Onay geri çekilirse','Öneri sonucu kaydedilmez.'],['Açıklanabilirlik','Sunulan gerekçe, hesaplamada gerçekten kullanılan verilere dayanır.']],
  doc+' Şekil 35, s. 91. Jüriye anlatım: İkinci onay kontrolünün, istek çalışırken tercihin değişmesi ihtimalini karşıladığını açıklayın. Alt kutunun iki dalını gösterin. Boş listenin geçerli sonuç olabileceğini, zorunlu kaynağa ulaşılamamasının farklı bir durum olduğunu belirtin.',
  'Şekil 35’ten yakın plan · Yeniden denetim ve sonuç');
 },
 9:async()=>{
  await evidence('Chen ER örneği · Hesap ve bağlı kayıtlar','Şekil 45, hesabın kimlik, rol ve geçmiş verileriyle ilişkisini gösteriyor.','diagram-er','Şekil 45, Hesap Chen varlık–ilişki diyagramı',
  [['Merkezde hesap','Hesap no, hesabın kimliğidir. E-posta, kullanıcı adı ve durum bu varlığa bağlıdır.'],['Harici giriş kimliği','Sağlayıcı ve sağlayıcı kimliği birlikte benzersizliği tanımlar.'],['Zayıf varlıklar','Bağlı oyun hesabı, silme talebi ve durum geçmişi çift dikdörtgenle gösterilir.']],
  doc+' Şekil 45, s. 101. Kaynak kod: auth-service V63__external_identities.sql. Jüriye anlatım: Hesap kutusundan başlayıp bir 1:N ilişkiyi örnekleyin. Ardından rol ile N:M ilişkiyi gösterin. Çift dikdörtgen ve kesikli alt çizginin anlamını sorun gelmeden bir cümleyle açıklayın. Harici kimliğin kavramsal birleşik anahtarını fiziksel UUID birincil anahtarından ayırın.',
  'Nihai gereksinim PDF’si · Şekil 45 · Sayfa 101');
  await detailed('Hesap ER diyagramı nasıl okunur?','Chen gösterimi, varlığı ilişkiden ve nitelikten ayırır.',[
   ['Varlık ve nitelik','Dikdörtgen varlığı, oval niteliği gösterir. Favori türler çift ovaldir çünkü bir hesap birden fazla tür seçebilir.'],
   ['Çokluk','Bir hesabın birden fazla harici giriş kaydı olabilir. Hesap ile rol arasındaki ilişki N:M olarak gösterilir.'],
   ['Kısmi anahtar','Platform, talep tarihi ve değişim zamanı kesikli alt çizgiyle işaretli. Bu değerler, ilgili hesabın kimliğiyle birlikte okunur.'],
   ['Tam katılım','Zayıf varlığın tanımlayıcı ilişkiye katılımı çift çizgiyle gösterilir. Örneğin bir silme talebi bağlandığı hesap üzerinden anlam kazanır.']
  ],doc+' Şekil 45, s. 101 ve ER gösterimi, s. 99. Jüriye anlatım: İki sembolü doğrudan şekil üzerinde gösterin. Tam katılım ile çokluğun ayrı kavramlar olduğunu vurgulayın. Olası soru: “Harici sağlayıcı kimliğinin tek başına yeterli olmamasının nedeni ne?” Yanıt: Farklı sağlayıcılar aynı kimlik metnini verebilir.',96);
 },
 10:async()=>{
  await detailed('Servis sınırlarında hata ve tutarlılık','Bir işlemin sonucu, kullanıcıya dönmeden önce asıl veri kaydına göre değerlendirilir.',[
   ['Yinelenen istek','Zaman aşımında yanıt gelmemesi, kaydın hiç yazılmadığını göstermez. Tekrar denemelerde çift işlem riskini ayrı test ederiz.'],
   ['Kısmi kesinti','İsteğe bağlı öneri kaynağı kaybolduğunda güvenli biçimde devam edilmesi, zorunlu kaynak eksikliğinde uygun hata gösterilmesi beklenir.'],
   ['Yetki ve görünürlük','Arayüz durum gösterir. Profil, sohbet, katılım ve içerik kısıtları ilgili servis tarafından da denetlenir.']
  ],doc+' s. 175–176, Sonuç ve Tartışma ile Mühendisliğin Zorlukları. Jüriye anlatım: Soyut mikroservis faydaları yerine bir olay örneği verin. İstek zaman aşımına uğrasa bile veri yazılmış olabilir. Kullanıcı durumunu ve servis kaydını nasıl doğrulayacağınızı söyleyin. Tasarım hedeflerini tamamlanmış tüm senaryolar gibi ifade etmeyin.');
 },
 11:async()=>{
  await detailed('KVKK ve erişilebilirlik kabul hedefleri','Gizlilik, görünürlük ve erişilebilirlik kullanıcı akışında test edilebilir.',[
   ['İzin ve veri kapsamı','Kişiselleştirme onayı, profil görünürlüğü ve harici entegrasyonların aktardığı alanlar ayrı ayrı değerlendirilir.'],
   ['18+ doğrulaması','Doğum tarihi beyana konu olabilir. Saklanan doğrulama sonucu ile yetişkin içerik gösterme isteği ayrı denetlenir.'],
   ['WCAG 2.2 AA','Klavyeyle kullanım, görünür odak, renk kontrastı, alan etiketleri ve hata bildirimleri öncelikli denetim örnekleridir.'],
   ['Doğrulama kanıtı','Sonuç, test adımları ile kayıt altına alınır. Uygunluk, kapsamı tanımlanmış testler üzerinden değerlendirilir.']
  ],doc+' Ek A, B ve C. W3C: https://www.w3.org/TR/WCAG22/ · KVKK: https://www.kvkk.gov.tr/Icerik/2050/Kisisel-Veriler . Jüriye anlatım: Erişilebilirlik için tek bir örnek verin: Tab ile filtre alanına gidip odak göstergesini kontrol etme. Mevzuat ve AA başlıklarını hedef ve doğrulama kapsamı olarak sunun. Hukuki veya erişilebilirlik sertifikası iddia etmeyin.',94);
  await detailed('Kabul senaryolarında neyi ölçüyoruz?','Kabul kriteri, gözlenen davranışla karşılaştırılabilir olmalı.',[
   ['01 · Kimlik','Geçerli giriş başarılı olur. Yetkisiz hesap işlemi reddedilir. Hatalı giriş sonrası kişisel bilgi açığa çıkmaz.'],
   ['02 · Katalog ve koleksiyon','Filtre seçilen sonuçları döndürür. Aynı koleksiyon işlemi tekrarlandığında gereksiz kayıt oluşmaz.'],
   ['03 · Öneri ve etkinlik','Onay geri çekilirse öneri kaydedilmez. Etkinlik katılımı veya iptali, koşullara göre kontenjan ve kullanıcı durumuna yansır.'],
   ['Kayıt altına alma','Sürüm, ortam, girdiler, beklenen sonuç ve gözlem kaydedilir. Engellenen test, başarı olarak işaretlenmez.']
  ],doc+' Tablo 44 ve 6.4 Test Planı. Jüriye anlatım: Tek bir kabul kriterini “ön koşul, eylem, beklenen sonuç” olarak okuyun. Canlı ortamda doğruladığınız ile dokümanda planlanan testleri ayırın. Jüri yüzde sorarsa raporu açın veya ölçülmediyse bunu belirtin.',95);
 },
 12:async()=>{
  await detailed('Yayımdan sonra bakım nasıl yürütülür?','Bakım planı sürüm kontrolü, izleme ve olay kapatma kararlarını birleştirir.',[
   ['Günlük ve haftalık izleme','Servis sağlığı, başarısız istekler, artan iş kuyrukları ve dış sağlayıcı hata eğilimleri kontrol edilir.'],
   ['Sürüm ve yedekleme','Flyway değişiklikleri sürümlenir. Deneme ortamında geri yükleme, şema uyumu ve temel kullanıcı akışları doğrulanır.'],
   ['Olayın kapanması','Kullanıcıya yansıyan belirti ortadan kalktığında ve göstergeler düzeldiğinde takip işiyle birlikte olay kapatılır.']
  ],doc+' 6.5 Bakım Planı, s. 174. Jüriye anlatım: Mesaj kaydedildiği hâlde bildirim gecikmesi örneğini verin. Önce asıl işlem kaydını, sonra bildirim iletimini inceleyin. Takvimin öneri olduğunu belirtin ve mevcut olmayan operasyonel ölçüm sonuçlarını varsaymayın.');
 },
 14:async()=>{
  await detailed('Jüri demosu için izlenecek akış','Bir örnek oyun üzerinden kısa ve baştan sona bir senaryo anlatın.',[
   ['1 · Oyunu bul','Oyun Keşfet sayfasında kısa bir filtreleme yapın, oyunun ayrıntı sayfasını açın ve ekrandaki bilgi gruplarını gösterin.'],
   ['2 · Kişisel bağ kur','Test hesabıyla koleksiyon veya favori işlemini uygulayın. Sonucun kayıtlı listeye nasıl yansıdığını gösterin.'],
   ['3 · Sosyal akışa geç','Bir takım ilanının oyun, platform ve rol alanlarını gösterin. Zaman kalırsa mesajlaşma veya etkinlik katılımını örnekleyin.'],
   ['Kesinti olursa','Aynı akışı tasarım ekranlarıyla açıklayın. Canlıda doğrulanamayan adımın durumunu açıkça ifade edin.']
  ],'Jüriye anlatım: Demodan önce test hesabı, örnek oyun ve filtre hazır olsun. Kişisel hesap, e-posta ya da anahtar görünür durumda olmasın. Pencere ve yazı boyutunu projeksiyona göre ayarlayın. Her tıklamadan önce beklenen sonucu bir cümleyle söyleyin. Yavaşlık olursa aynı işlemi tekrar tekrar başlatmayın, sunumdaki ekran görüntüsüne dönün.',94);
  await detailed('Jüri soruları için üç kısa yanıt','Yanıtı önce kararla, sonra projedeki örnekle destekleyin.',[
   ['Neden mikroservis?','Kimlik, katalog ve mesajlaşmanın veri sahipliği ve değişim nedenleri farklıdır. Bu ayrımın bedeli ağ bağımlılığı ve tutarlılık sorumluluğudur.'],
   ['Veri eksikse ne olur?','Öneri, yeterli izinli veri varsa kısıtlı girdilerle sürebilir. Zorunlu kaynak yoksa ya da veri yetmiyorsa uygun hata veya tercih seçimi akışı gösterilir.'],
   ['Proje nasıl doğrulanır?','Kabul kriterleri, test verisi ve beklenen sonuç eşleştirilir. Otomatik kontroller tarayıcı, servis ve erişilebilirlik testleriyle tamamlanır.']
  ],'Jüriye anlatım: Her yanıtı 30–45 saniyede tamamlayın. Mimari tercih sorusunda ekip alanlarının bağımsızlığıyla ağ maliyetini birlikte söyleyin. Test sorusunda kanıtı açabileceğiniz belge veya raporu belirtin. Bilmediğiniz güncel uygulama durumu için teyit gerektiğini açıkça söyleyin.');
 }
};

{
const s=page('Sunumu, oyuncunun bir oyunu bulup birlikte oynayacağı kişilere ulaşma ihtiyacıyla açın. '+poster+' '+doc);
await pic(s,'witcher',604,0,676,720,'cover','Tanıtım posterindeki The Witcher 3 katalog görseli');
slab(s,0,0,604,720,C.deep);
slab(s,0,0,604,8,C.red);
await pic(s,'logo',64,58,142,47,'contain','LTZ logosu');
txt(s,'LobbyTwoZero',62,176,525,86,54,{bold:true,name:'Title'});
txt(s,'Oyun keşfi ve takım bulma',66,283,485,85,28,{bold:true,color:C.pink,name:'Subtitle'});
txt(s,'Doğuş Üniversitesi · Yazılım Mühendisliği\nYM 491 Araştırma Projesi',66,512,510,63,16,{color:C.muted});
txt(s,'Danışman · Dr. Öğr. Üyesi Mustafa Zahid Gürbüz',66,620,510,50,14,{color:C.white});
}
enrich(1);
if(extra[1]) await extra[1]();
{
const s=await regular('Oyuncu neden farklı platformlara gidiyor?','Oyun kararı, kişisel arşiv ve birlikte oynama ihtiyacı ayrı araçlara dağılıyor.',doc+' Bölüm 2 ve Tablo 6. Rakip kaynakları: https://backloggd.com/about · https://rawg.io/apidocs · https://gametree.me/docs/lfg-bot-introduction/');
const rows=[['Backloggd','Oynama günlüğü ve koleksiyon'],['RAWG','Oyun kataloğu ve keşif'],['GameTree','Oyuncu eşleştirme ve grup koordinasyonu']];
for(const [i,[a,b]] of rows.entries()){
 const y=226+i*89;
 rule(s,84,y+65,676);txt(s,a,85,y,198,42,22,{bold:true});txt(s,b,290,y+3,470,48,18,{color:C.muted});
}
slab(s,801,226,4,261,C.red);
txt(s,'LTZ’nin yaklaşımı',828,229,344,38,20,{bold:true,color:C.pink});
txt(s,'Oyun keşfinden koleksiyona ve takım bulmaya aynı oyun bağlamında geçiş.',828,286,355,174,27,{bold:true});
}
enrich(2);
if(extra[2]) await extra[2]();
{
const s=await regular('Katalogdan üç oyun','Oyuncu, katalogdan oyun ayrıntısına, incelemelere ve kişisel arşivine geçebilir.',poster+' '+doc+' Oyun keşfi ve kütüphane gezinme modeli.');
for(const [i,[key,t,d]] of [
 ['witcher','The Witcher 3: Wild Hunt','Açık dünya rol yapma'],
 ['cyberpunk','Cyberpunk 2077','Aksiyon ve rol yapma'],
 ['rdr','Red Dead Redemption 2','Aksiyon ve macera']
].entries()){
 const x=84+i*374;
 await pic(s,key,x,222,350,210,'cover',t);
 slab(s,x,222,350,3,i===1?C.pink:C.red);
 txt(s,t,x,463,350,62,20,{bold:true});
 txt(s,d,x,535,350,38,16,{color:C.muted});
}
}
enrich(3);
if(extra[3]) await extra[3]();
{
const s=await regular('Bir oyundan ekibe giden akış','Katalog, kişisel kayıtlar ve oyun arkadaşı ilanları aynı oyun kimliğiyle ilişkilendirilir.',doc+' Bölüm 3.4.1 ve 3.4.6.1. Arayüzdeki izin koşulları servis katmanında da doğrulanır.');
const steps=[['Keşfet','Tür, platform veya dil filtresi uygula.'],['İncele','Oyun ayrıntıları ve oyuncu görüşlerine bak.'],['Arşivle','Favorilerini ve bitirdiğin oyunları düzenle.'],['Takım bul','Rol ve platforma göre uygun ilanı seç.']];
steps.forEach(([a,b],i)=>{
 const x=84+i*286;
 txt(s,String(i+1).padStart(2,'0'),x,235,82,55,31,{bold:true,color:C.pink});
 slab(s,x,302,237,2,C.line);
 item(s,a,b,x,330,233,23);
 if(i<3)arrow(s,x+243,280,30);
});
txt(s,'Sosyal akışlar · Mesajlaşma · Etkinlik takvimi',84,552,1050,42,18,{color:C.muted});
}
enrich(4);
if(extra[4]) await extra[4]();
{
const s=await regular('Oyun keşfi ve ayrıntı ekranı','Arayüz tasarımında filtreleme ile oyun ayrıntısı arasındaki geçiş.',doc+' Sayfa 123–124. Görseller dokümandaki ekran tasarımlarıdır.');
for(const [i,[k,t]] of [['browse','Oyun Keşfet'],['detail','Oyun Detayı']].entries()){
 const x=84+i*568;
 await pic(s,k,x,204,545,361,'contain',t+' tasarımı');
 txt(s,t,x,579,545,41,18,{bold:true,align:'center'});
}
}
enrich(5);
if(extra[5]) await extra[5]();
{
const s=await regular('Donanım profili ve oyun önerileri','İzinli tercihler ve kullanılabilir veriler öneri üretimini besler.',doc+' Şekil 35, sayfa 91 ve Sana Özel ekran tasarımı, sayfa 136. Diyagram gereksinimdeki davranışı gösterir.');
await pic(s,'rec',82,197,725,393,'contain','Sana Özel öneri ekranı tasarımı');
rule(s,842,231,334);
item(s,'Onay','Kişiselleştirme isteği için onay kontrol edilir.',842,249,338,19);
item(s,'Gerekçe','Öneri açıklaması hesaplamada kullanılan verilere dayanır.',842,388,338,19);
txt(s,'Eksik isteğe bağlı veri dışlanır. Yeterli veri varsa akış sürer.',842,531,338,88,16,{color:C.muted});
}
enrich(6);
if(extra[6]) await extra[6]();
{
const s=await regular('Takım ilanları ve mesajlaşma','Oyuncular ilanları inceleyebilir ve ekipleriyle doğrudan mesajlaşabilir.',doc+' Sayfa 145 ve 148. Görseller dokümandaki ekran tasarımlarıdır.');
for(const [i,[k,t]] of [['lfp','Oyun Arkadaşı İlanları'],['chat','Birebir Mesajlaşma']].entries()){
 const x=84+i*568;
 await pic(s,k,x,204,545,361,'contain',t+' tasarımı');
 txt(s,t,x,579,545,41,18,{bold:true,align:'center'});
}
}
enrich(7);
if(extra[7]) await extra[7]();
{
const s=await regular('Tek giriş noktası, servis başına veri sahipliği','Web istemcisi isteklerini API Gateway üzerinden ilgili servise gönderir.',repo+' · docs/architecture.md ve backend/services dizini. '+poster+' Sunumda topoloji, projedeki katmanların sadeleştirilmiş görünümüdür.');
const cols=[['Web istemcisi','Next.js · React'],['API Gateway','Spring Cloud Gateway'],['17 mikroservis','Java · Spring Boot'],['Veri katmanı','PostgreSQL · Flyway']];
cols.forEach(([a,b],i)=>{
 const x=84+i*284;
 slab(s,x,258,245,122,C.panel);
 slab(s,x,258,245,3,i===2?C.pink:C.red);
 txt(s,a,x+15,286,218,35,20,{bold:true,align:'center'});
 txt(s,b,x+8,333,229,30,14,{color:C.muted,align:'center'});
 if(i<3)arrow(s,x+246,304,37);
});
txt(s,'Servisler kendi veri tabanını yönetir. Servisler arası erişim tanımlı API sözleşmelerinden geçer.',84,448,1096,103,23,{color:C.muted});
}
enrich(8);
if(extra[8]) await extra[8]();
{
const s=await regular('17 servis altı iş alanına ayrılıyor','Gruplar, proje ekibinin sorumluluklarını ve veri sahipliğini görünür kılıyor.',poster+' '+repo+' · backend/services. API Gateway 17 iş servisine dahil edilmez.');
const g=[['Oyun','Game · Library · Review'],['Kimlik','Auth · User · Mail'],['Sosyal','Social · Messaging · LFP'],['Topluluk','Community · Content · Event'],['Donanım ve öneri','Hardware · Performance · Recommendation'],['Yönetim ve bildirim','Admin · Notification']];
for(const [i,[a,b]] of g.entries()){
 const col=i%2,row=Math.floor(i/2),x=84+col*574,y=224+row*119;
 rule(s,x,y,530);txt(s,a,x,y+15,530,38,21,{bold:true});txt(s,b,x,y+61,530,38,17,{color:C.muted});
}
}
enrich(9);
if(extra[9]) await extra[9]();
{
const s=await regular('Kritik örnek · Etkinlik katılımı','Bir işlemde üyelik, uygunluk ve kontenjan birlikte değerlendirilir.',doc+' EVT-08–13, etkinlik sıralama ve durum modelleri. Sunumdaki akış, kavramsal kabul senaryosudur.');
const a=['Etkinliği aç','Katılım iste','Koşulları doğrula','Sonucu göster'];
a.forEach((n,i)=>{
 const x=84+i*286;slab(s,x,229,248,75,C.panel);
 txt(s,n,x+10,252,228,34,18,{bold:true,align:'center'});
 if(i<3)arrow(s,x+250,248,35);
});
rule(s,84,353,1105);
item(s,'Kabul edildi','Katılım kaydı oluşturulur, kontenjan ve kullanıcı durumu güncellenir.',84,390,484,21);
item(s,'Koşul sağlanmadı','Yer yoksa veya kısıtlama geçerliyse, sonuç uygun durum bilgisiyle sunulur.',651,390,512,21);
}
enrich(10);
if(extra[10]) await extra[10]();
{
const s=await regular('Testler kullanıcı akışından servis kuralına iner','Kabul planı, başarılı işlemler kadar yetkisiz ve kesintili senaryoları da kapsar.',doc+' Bölüm 6.4 ve Tablo 44. '+repo+' · docs/engineering.md. Araç listesi doğrulanmıştır, testlerin tamamına ilişkin bir başarı iddiası yoktur.');
const rows=[
 ['Birim ve entegrasyon','JUnit · Spring Boot Test · JaCoCo','Servis kuralları, kalıcılık, olumsuz durumlar'],
 ['Arayüz ve tarayıcı','Vitest · Testing Library · Playwright','Katalog, oturum, koleksiyon ve erişilebilirlik'],
 ['Depo kalite kontrolleri','Checkstyle · PMD · SonarQube','Statik analiz ve CI doğrulama akışları']
];
rows.forEach(([a,b,c],i)=>{
 const y=218+i*125;rule(s,84,y,1109);txt(s,a,84,y+18,350,55,20,{bold:true});txt(s,b,446,y+19,725,36,17,{color:C.pink});txt(s,c,446,y+58,725,38,16,{color:C.muted});
});
}
enrich(11);
if(extra[11]) await extra[11]();
{
const s=await regular('12 haftalık önerilen çalışma planı','Göreli haftalar ve paralel iş paketleri · gerçekleşen proje takvimi değildir.',doc+' Tablo 40 ve 42. Kısaltılmış zaman çizelgesi hazırlanırken çalışma paketleri aynı dönemlerde tutulmuştur.');
const x0=405, step=61, y0=227;
const rows=[['Analiz ve kabul ölçütleri',1,2],['Mimari ve modeller',2,4],['Servis ve arayüz geliştirme',4,8],['Entegrasyon ve doğrulama',7,11],['Teslim hazırlığı',11,12]];
for(let i=0;i<12;i++){
 txt(s,String(i+1),x0+i*step,y0,step,27,13,{align:'center',color:C.muted});
 slab(s,x0+i*step,y0+35,1,291,C.line);
}
slab(s,x0+12*step,y0+35,1,291,C.line);
rows.forEach(([a,start,end],i)=>{
 const y=y0+51+i*52;txt(s,a,84,y,301,41,17,{bold:true});
 slab(s,x0+(start-1)*step+4,y+2,(end-start+1)*step-8,24,i%2===0?C.pink:C.red);
});
}
enrich(12);
if(extra[12]) await extra[12]();
{
const s=await regular('Ekibin proje sorumlulukları','Doğuş Üniversitesi · Yazılım Mühendisliği',poster+' '+doc+' Biyografi bölümü. Portreler tanıtım posterinden alınmıştır.');
const people=[['alper','Alper Temiz','Donanım, performans\nve öneri'],['hamza','Hamza Taşbay','Oyun, kütüphane\nve inceleme'],['kerem','Kerem Kalyoncu','Kimlik, kullanıcı\nve e-posta'],['nisa','Nisa Camcı','Topluluk, içerik\nve etkinlik'],['umut','Umut Yeşilyurt','Sosyal, mesajlaşma\nve takım bulma']];
for(const [i,[k,n,d]] of people.entries()){
 const x=75+i*229;
 await pic(s,k,x+18,226,174,174,'contain',n);
 txt(s,n,x,431,210,41,17,{bold:true,align:'center'});
 txt(s,d,x,484,210,78,15,{color:C.muted,align:'center'});
}
}
enrich(13);
if(extra[13]) await extra[13]();
{
const s=await regular('Teslim kapsamı ve kabul ölçütleri','Gereksinim, sistem modeli, ekran çizimi ve test senaryosu birlikte izlenebilir.',doc+' Bölüm 6.4, 7, 8 ve Ek B–C. Erişilebilirlik ve canlı performans, uygulamanın üzerinde ölçülecek kabul alanlarıdır.');
const items=[['109 şekil','59 ana diyagram ve 50 ekran çizimi'],['44 tablo','Gereksinimler, kabul ölçütleri ve çalışma planı'],['8 sıralama modeli','Ana etkileşimlerin servisler arasındaki akışı']];
for(const [i,[a,b]] of items.entries()){
 const x=84+i*374;
 txt(s,a,x,226,352,76,31,{bold:true,color:C.pink});
 rule(s,x,317,348);
 txt(s,b,x,348,344,114,20,{color:C.muted});
}
txt(s,'Canlı performans ve WCAG 2.2 AA uygunluğu uygulama üzerinde ayrıca doğrulanır.',84,529,1100,72,20,{bold:true});
}
enrich(14);
if(extra[14]) await extra[14]();
{
 const s=page('Sorular için teknik mimari, senaryolar veya kabul planı üzerinden ilerleyin. '+repo+' '+poster+' '+doc);
 slab(s,0,0,1280,8,C.red);
 await pic(s,'logo',75,61,147,50,'contain','LTZ logosu');
 txt(s,'Teşekkürler',73,225,725,95,50,{bold:true,name:'Title'});
 txt(s,'Sorular ve demo',78,346,665,65,29,{color:C.pink,bold:true});
 txt(s,'LobbyTwoZero · YM 491 Araştırma Projesi',78,614,880,41,16,{color:C.muted});
 slab(s,881,196,273,283,C.panel);
 await pic(s,'qr',911,215,213,213,'contain','Proje deposu QR kodu');
 txt(s,'Proje deposu',900,443,235,30,16,{align:'center',bold:true});
}
enrich(15);
const out=path.join(root,'output','pptx');
await fs.mkdir(out,{recursive:true});
const presentationFile=await PresentationFile.exportPptx(deck);
await presentationFile.save(path.join(out,'LobbyTwoZero-Juri-Sunumu-Detayli.pptx'));
for (const [i,s] of deck.slides.items.entries()){
 const png=await deck.export({slide:s,format:'png',scale:0.7});
 await fs.writeFile(path.join(dir,'expanded-'+String(i+1).padStart(2,'0')+'.png'),new Uint8Array(await png.arrayBuffer()));
}
console.log('Exported',count,'slides');

