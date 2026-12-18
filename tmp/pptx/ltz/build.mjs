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
const doc='Kaynak: LTZ Gereksinim Analiz Belgesi, nihai 182 sayfalık sürüm.';
const poster='Görsel kaynağı: LobbyTwoZero Tanıtım Posteri, koyu sürüm.';
const repo='Proje deposu: https://github.com/alperrte/lobbytwozero';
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
{
const s=await regular('Oyun keşfi ve ayrıntı ekranı','Arayüz tasarımında filtreleme ile oyun ayrıntısı arasındaki geçiş.',doc+' Sayfa 123–124. Görseller dokümandaki ekran tasarımlarıdır.');
for(const [i,[k,t]] of [['browse','Oyun Keşfet'],['detail','Oyun Detayı']].entries()){
 const x=84+i*568;
 await pic(s,k,x,204,545,361,'contain',t+' tasarımı');
 txt(s,t,x,579,545,41,18,{bold:true,align:'center'});
}
}
{
const s=await regular('Donanım profili ve oyun önerileri','İzinli tercihler ve kullanılabilir veriler öneri üretimini besler.',doc+' Şekil 35, sayfa 91 ve Sana Özel ekran tasarımı, sayfa 136. Diyagram gereksinimdeki davranışı gösterir.');
await pic(s,'rec',82,197,725,393,'contain','Sana Özel öneri ekranı tasarımı');
rule(s,842,231,334);
item(s,'Onay','Kişiselleştirme isteği için onay kontrol edilir.',842,249,338,19);
item(s,'Gerekçe','Öneri açıklaması hesaplamada kullanılan verilere dayanır.',842,388,338,19);
txt(s,'Eksik isteğe bağlı veri dışlanır. Yeterli veri varsa akış sürer.',842,531,338,88,16,{color:C.muted});
}
{
const s=await regular('Takım ilanları ve mesajlaşma','Oyuncular ilanları inceleyebilir ve ekipleriyle doğrudan mesajlaşabilir.',doc+' Sayfa 145 ve 148. Görseller dokümandaki ekran tasarımlarıdır.');
for(const [i,[k,t]] of [['lfp','Oyun Arkadaşı İlanları'],['chat','Birebir Mesajlaşma']].entries()){
 const x=84+i*568;
 await pic(s,k,x,204,545,361,'contain',t+' tasarımı');
 txt(s,t,x,579,545,41,18,{bold:true,align:'center'});
}
}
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
{
const s=await regular('17 servis altı iş alanına ayrılıyor','Gruplar, proje ekibinin sorumluluklarını ve veri sahipliğini görünür kılıyor.',poster+' '+repo+' · backend/services. API Gateway 17 iş servisine dahil edilmez.');
const g=[['Oyun','Game · Library · Review'],['Kimlik','Auth · User · Mail'],['Sosyal','Social · Messaging · LFP'],['Topluluk','Community · Content · Event'],['Donanım ve öneri','Hardware · Performance · Recommendation'],['Yönetim ve bildirim','Admin · Notification']];
for(const [i,[a,b]] of g.entries()){
 const col=i%2,row=Math.floor(i/2),x=84+col*574,y=224+row*119;
 rule(s,x,y,530);txt(s,a,x,y+15,530,38,21,{bold:true});txt(s,b,x,y+61,530,38,17,{color:C.muted});
}
}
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
const out=path.join(root,'output','pptx');
await fs.mkdir(out,{recursive:true});
const presentationFile=await PresentationFile.exportPptx(deck);
await presentationFile.save(path.join(out,'LobbyTwoZero-Proje-Sunumu.pptx'));
for (const [i,s] of deck.slides.items.entries()){
 const png=await deck.export({slide:s,format:'png',scale:0.7});
 await fs.writeFile(path.join(dir,'slide-'+String(i+1).padStart(2,'0')+'.png'),new Uint8Array(await png.arrayBuffer()));
}
console.log('Exported',count,'slides');

