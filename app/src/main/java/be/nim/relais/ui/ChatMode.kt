package be.nim.relais.ui

import be.nim.relais.Svc
import org.json.JSONObject

/**
 * Mode « discussion » des clients web : ouvre la bonne conversation, cache tout ce qui n'est pas elle
 * (liste, bandeau, volet d'infos) et met la page à l'échelle d'un téléphone. On ne touche qu'à l'affichage :
 * c'est le vrai client officiel qui envoie, reçoit et marque comme lu.
 */
object ChatMode {
    /** Largeur de mise en page (px CSS) : assez pour que le client reste stable, assez étroit pour rester lisible. */
    private const val WIDTH = 520

    fun script(svc: Svc, name: String, direct: Boolean): String {
        val (main, hide, rows, open) = when (svc) {
            Svc.WHATSAPP -> listOf(
                "#main",
                "#side,header[data-tab],[data-icon=\"chats-filled\"],[data-icon=\"chats-outline\"],[data-icon=\"status-refreshed\"]",
                "#pane-side span[title]",
                // WhatsApp Web n'a pas d'adresse par discussion : on « clique » sur la ligne, comme à la souris
                "var row=hit.closest('[role=\"listitem\"],[role=\"row\"]')||hit;['mousedown','mouseup','click'].forEach(function(t){row.dispatchEvent(new MouseEvent(t,{bubbles:true,cancelable:true,view:window}));});"
            )
            else -> listOf(
                "[role=\"main\"]",
                "[role=\"banner\"],[role=\"navigation\"],[role=\"complementary\"]",
                "a[href*=\"/t/\"] span[dir=\"auto\"]",
                "var a=hit.closest('a');if(a&&location.href!==a.href)location.href=a.href;"
            )
        }
        // Messenger a une adresse par discussion : ouverte par son lien, c'est forcément la bonne
        val byUrl = svc != Svc.WHATSAPP && direct
        val q = JSONObject.quote(name.trim().lowercase())
        return """(function(){
var d=document;if(!d.body)return 'wait';
var m=d.querySelector('meta[name=viewport]');if(!m){m=d.createElement('meta');m.name='viewport';d.head.appendChild(m);}
if(m.content!=='width=$WIDTH')m.content='width=$WIDTH';
var main=d.querySelector('$main');
var want=$q;
var title='';if(main){var h=main.querySelector('header')||main;var ts=h.querySelectorAll('span[title],h1,h2,span[dir=\"auto\"]');for(var i=0;i<ts.length&&!title;i++){title=(ts[i].getAttribute('title')||ts[i].innerText||'').trim().toLowerCase();}}
var good=main&&title&&(title===want||title.indexOf(want)===0||want.indexOf(title)===0);
if(!good&&main&&$byUrl&&location.pathname.indexOf('/t/')>=0)good=true;
if(!good){
 if(window.__relaisTried&&Date.now()-window.__relaisTried<2500)return 'opening';
 var hs=d.querySelectorAll('$rows');var hit=null;
 for(var j=0;j<hs.length&&!hit;j++){var t=(hs[j].getAttribute('title')||hs[j].innerText||'').trim().toLowerCase();if(t===want)hit=hs[j];}
 for(var k=0;k<hs.length&&!hit;k++){var t2=(hs[k].getAttribute('title')||hs[k].innerText||'').trim().toLowerCase();if(t2&&(t2.indexOf(want)===0||want.indexOf(t2)===0))hit=hs[k];}
 if(!hit)return hs.length?'absent':'wait';
 window.__relaisTried=Date.now();$open
 return 'opening';
}
d.querySelectorAll('$hide').forEach(function(t){if(main.contains(t)||t.contains(main))return;var n=t;while(n.parentElement&&!n.parentElement.contains(main))n=n.parentElement;if(n!==d.body&&n!==d.documentElement)n.style.setProperty('display','none','important');});
var n=main;while(n&&n!==d.body){n.style.setProperty('max-width','none','important');n.style.setProperty('min-width','0','important');n.style.setProperty('flex-grow','1','important');n=n.parentElement;}
d.documentElement.style.setProperty('min-width','0','important');d.body.style.setProperty('min-width','0','important');
return 'ok';
})()"""
    }
}
