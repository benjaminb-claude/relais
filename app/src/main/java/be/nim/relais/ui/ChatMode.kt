package be.nim.relais.ui

import be.nim.relais.Svc
import org.json.JSONObject

/**
 * Mode « discussion » des clients web : ouvre la bonne conversation, cache tout ce qui n'est pas elle
 * (liste, bandeau, volet d'infos) et met la page à l'échelle d'un téléphone. On ne touche qu'à l'affichage :
 * c'est le vrai client officiel qui envoie, reçoit et marque comme lu.
 */
object ChatMode {
    /** Largeur de départ (px CSS) ; Le Relais retient ensuite celle qui a marché pour chaque messagerie. */
    const val WIDTH = 520

    /** Défait le mode discussion quand la page retourne en coulisse. */
    const val RESET = "(function(){(window.__relaisHidden||[]).forEach(function(e){e.style.removeProperty('display')});var pn=window.__relaisPane;if(pn)['position','top','left','width','height','z-index','margin'].forEach(function(k){pn.style.removeProperty(k);});document.documentElement.style.removeProperty('--header-height');var mo=window.__relaisMetaOrig;var mm=document.querySelector('meta[name=viewport]');if(mm){if(mo===null||mo===undefined)mm.remove();else mm.content=mo;}['__relaisHidden','__relaisW','__relaisOff','__relaisLogged','__relaisTried','__relaisClicks','__relaisSize','__relaisRz','__relaisPane','__relaisMetaOrig','__relaisDone','__relaisFrom','__relaisNavs','__relaisStickyAt'].forEach(function(k){window[k]=undefined});document.documentElement.style.removeProperty('overflow-x');if(document.body)document.body.style.removeProperty('overflow-x');window.dispatchEvent(new Event('resize'));})()"

    fun script(svc: Svc, name: String, path: String?, width: Int): String {
        val (main, hide, rows, open) = when (svc) {
            Svc.WHATSAPP -> listOf(
                "#main",
                "#side,header[data-tab],[data-icon=\"chats-filled\"],[data-icon=\"chats-outline\"],[data-icon=\"status-refreshed\"]",
                "#pane-side span[title]",
                // WhatsApp Web n'a pas d'adresse par discussion : on « clique » sur la ligne, comme à la souris
                "var rr=hit.getBoundingClientRect();var o={bubbles:true,cancelable:true,view:window,clientX:rr.left+5,clientY:rr.top+5,button:0};['pointerdown','mousedown','pointerup','mouseup','click'].forEach(function(t){hit.dispatchEvent(t.indexOf('pointer')===0?new PointerEvent(t,o):new MouseEvent(t,o));});"
            )
            else -> listOf(
                "[role=\"main\"]",
                "[role=\"banner\"],[role=\"navigation\"],[role=\"complementary\"]",
                "a[href*=\"/t/\"] span[dir=\"auto\"]",
                "var a=hit.closest('a');if(a&&location.href!==a.href)location.href=a.href;"
            )
        }
        // Messenger a une adresse par discussion : ouverte par son lien, c'est forcément la bonne
        val byUrl = if (svc != Svc.WHATSAPP && path != null) JSONObject.quote(path) else "null"
        val q = JSONObject.quote(name.trim().lowercase())
        return """(function(){
var d=document;if(!d.body)return 'wait';
if(window.__relaisOff)return 'plein';
var m=d.querySelector('meta[name=viewport]');if(window.__relaisMetaOrig===undefined)window.__relaisMetaOrig=m?m.content:null;if(!m){m=d.createElement('meta');m.name='viewport';d.head.appendChild(m);}
var W=window.__relaisW||(window.__relaisW=$width);var C='width='+W+',user-scalable=no';
if(m.content!==C)m.content=C;
d.documentElement.style.setProperty('overflow-x','hidden','important');d.body.style.setProperty('overflow-x','hidden','important');if(window.scrollX)window.scrollTo(0,window.scrollY);
var hh=innerWidth+'x'+innerHeight;if(window.__relaisSize!==hh||(window.__relaisRz||0)<4){window.__relaisSize=hh;window.__relaisRz=(window.__relaisRz||0)+1;window.dispatchEvent(new Event('resize'));}
var main=d.querySelector('$main');
var want=$q;
var title='';if(main){var h=main.querySelector('header')||main;var ts=h.querySelectorAll('span[title],h1,h2,span[dir=\"auto\"]');for(var i=0;i<ts.length&&!title;i++){title=(ts[i].getAttribute('title')||ts[i].innerText||'').trim().toLowerCase();}}
var good=main&&title&&(title===want||title.indexOf(want)===0||want.indexOf(title)===0);
var cur=location.pathname.replace(/\/$/,'');
var P=$byUrl;var onP=P&&cur.slice(-P.length)===P;if(!good&&main&&onP)good=true;
if(!good&&main&&window.__relaisFrom!==undefined&&cur!==window.__relaisFrom&&cur.indexOf('/t/')>=0)good=true;
if(window.__relaisDone)good=!!main;else if(good)window.__relaisDone=1;
if(P&&!good&&!onP){if(window.__relaisTried&&Date.now()-window.__relaisTried<3000)return 'opening';window.__relaisNavs=(window.__relaisNavs||0)+1;if(window.__relaisNavs>3)return 'absent';window.__relaisTried=Date.now();window.__relaisFrom=cur;var al=d.querySelector('a[href*="'+P+'"]');if(al)al.click();else location.href='https://www.facebook.com/messages'+P+'/';return 'opening';}
if(!good){
 if(window.__relaisTried&&Date.now()-window.__relaisTried<2500)return 'opening';
 var hs=d.querySelectorAll('$rows');var hit=null;
 for(var j=0;j<hs.length&&!hit;j++){var t=(hs[j].getAttribute('title')||hs[j].innerText||'').trim().toLowerCase();if(t===want)hit=hs[j];}
 for(var k=0;k<hs.length&&!hit;k++){var t2=(hs[k].getAttribute('title')||hs[k].innerText||'').trim().toLowerCase();if(t2&&(t2.indexOf(want)===0||want.indexOf(t2)===0))hit=hs[k];}
 if(!hit)return hs.length?'absent':'wait';
 window.__relaisClicks=(window.__relaisClicks||0)+1;if(window.__relaisClicks>6)return 'absent';
 window.__relaisTried=Date.now();$open
 return 'opening';
}
var box=null;[].slice.call(d.querySelectorAll('[role="textbox"][contenteditable="true"],footer [contenteditable="true"]')).forEach(function(b){var rb=b.getBoundingClientRect();if(!box&&rb.width>60&&rb.height>0&&rb.left<innerWidth&&rb.right>0)box=b;});
if(!box&&window.__relaisW<1300){window.__relaisW+=130;m.content='width='+window.__relaisW+',user-scalable=no';return 'opening';}
var pane=window.__relaisPane;
if(!pane||!d.contains(pane)||(box&&!pane.contains(box))){pane=main;if(box){var p=box;while(p.parentElement&&p.parentElement!==d.body&&p.getBoundingClientRect().height<innerHeight*0.6&&!p.parentElement.querySelector('$hide'))p=p.parentElement;pane=p;}
 var rz=pane.getBoundingClientRect();if(rz.width<50||rz.height<50)return 'opening';window.__relaisPane=pane;}
var r0=pane.getBoundingClientRect();
var hid=window.__relaisHidden||(window.__relaisHidden=[]);
d.querySelectorAll('$hide').forEach(function(t){if(pane.contains(t)||t.contains(pane))return;var n=t;while(n.parentElement&&!n.parentElement.contains(pane))n=n.parentElement;if(n===d.body||n===d.documentElement||(box&&n.contains(box)))return;if(n.style.display!=='none'){n.style.setProperty('display','none','important');hid.push(n);}});
var n=pane;while(n&&n!==d.body){n.style.setProperty('max-width','none','important');n.style.setProperty('min-width','0','important');n.style.setProperty('flex-grow','1','important');n=n.parentElement;}
d.documentElement.style.setProperty('min-width','0','important');d.body.style.setProperty('min-width','0','important');
var ps={position:'fixed',top:'0',left:'0',width:'100vw',height:innerHeight+'px',margin:'0'};for(var k2 in ps)pane.style.setProperty(k2,ps[k2],'important');
d.documentElement.style.setProperty('--header-height','0px');
if(!window.__relaisStickyAt||Date.now()-window.__relaisStickyAt>4000){window.__relaisStickyAt=Date.now();var pt=pane.getBoundingClientRect().top;[].slice.call(pane.querySelectorAll('div,header')).forEach(function(e){var cs=getComputedStyle(e);if((cs.position==='sticky'||cs.position==='fixed')&&parseFloat(cs.top)>0&&parseFloat(cs.top)<=200)e.style.setProperty('top','0px','important');});}
var r1=pane.getBoundingClientRect();
if(r1.width<100||r1.height<100||r1.right<10||r1.left>innerWidth-10){
 hid.forEach(function(e){e.style.removeProperty('display');});window.__relaisHidden=[];window.__relaisOff=1;['position','top','left','width','height','z-index','margin'].forEach(function(k){pane.style.removeProperty(k);});window.__relaisPane=null;if(window.__relaisMetaOrig===null)m.remove();else m.content=window.__relaisMetaOrig;
 return 'plein:'+JSON.stringify({mains:d.querySelectorAll('[role="main"]').length,box:!!box,avant:[Math.round(r0.left),Math.round(r0.width),Math.round(r0.height)],apres:[Math.round(r1.left),Math.round(r1.width),Math.round(r1.height)],caches:hid.length,vue:innerWidth+'x'+innerHeight,url:location.pathname});
}
if(!window.__relaisLogged){window.__relaisLogged=1;return 'ok:'+window.__relaisW+':'+JSON.stringify({mains:d.querySelectorAll('[role="main"]').length,box:!!box,zone:[Math.round(r1.left),Math.round(r1.top),Math.round(r1.width),Math.round(r1.height)],caches:hid.length,vue:innerWidth+'x'+innerHeight,url:location.pathname});}
return 'ok:'+window.__relaisW;
})()"""
    }
}
