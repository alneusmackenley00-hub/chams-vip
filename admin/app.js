var DB="https://chamsvip-af289-default-rtdb.firebaseio.com";
// sha256 de "chamsvip" — cambia esto si quieres otra contraseña
var ADMIN_PW_HASH="9d2b69b4ec2ed1165ece4d6028903a5a93e782ca316f7b85afad193d543e5e5f";
var $=function(s){return document.querySelector(s)};
function msg(el,t,err){var e=$(el);e.textContent=t;e.className="msg"+(err?" err":"");}
function api(path,method,body){
  var o={method:method||"GET"};
  if(body!==undefined){o.body=JSON.stringify(body);}
  return fetch(DB+"/"+path+".json",o).then(function(r){return r.json()});
}
async function sha256(txt){
  try{
    var b=new TextEncoder().encode(txt);
    var h=await crypto.subtle.digest("SHA-256",b);
    return Array.from(new Uint8Array(h)).map(function(x){return x.toString(16).padStart(2,"0")}).join("");
  }catch(e){ return null; }
}

var lockTimer=null;
function resetLock(){
  clearTimeout(lockTimer);
  lockTimer=setTimeout(function(){
    localStorage.removeItem("chams_admin");
    location.reload();
  }, 10*60*1000); // auto logout 10 min
}
document.addEventListener("click",resetLock);
document.addEventListener("keydown",resetLock);

function isLogged(){return localStorage.getItem("chams_admin")==="1";}
function showApp(){ $("#login").classList.add("hidden"); $("#app").classList.remove("hidden"); loadAll(); resetLock(); }
$("#enter").onclick=async function(){
  var v=$("#pw").value;
  var h=await sha256(v);
  if(h===ADMIN_PW_HASH){localStorage.setItem("chams_admin","1");showApp();}
  else msg("#loginMsg","Contraseña incorrecta",true);
};
$("#logout").onclick=function(){localStorage.removeItem("chams_admin");location.reload();};
$("#pw").addEventListener("keydown",function(e){if(e.key==="Enter")$("#enter").click();});

document.querySelectorAll(".tab").forEach(function(t){
  t.onclick=function(){
    document.querySelectorAll(".tab").forEach(function(x){x.classList.remove("on")});
    t.classList.add("on");
    ["keys","links","login","menu","maint","upd"].forEach(function(k){$("#p-"+k).classList.add("hidden")});
    $("#p-"+t.dataset.t).classList.remove("hidden");
  };
});

function rnd(n){var c="ABCDEFGHJKLMNPQRSTUVWXYZ23456789",s="";for(var i=0;i<n;i++)s+=c[Math.floor(Math.random()*c.length)];return s;}
function fmtDate(ms){try{return new Date(ms).toLocaleString();}catch(e){return ms;}}
function daysLeft(k){
  if(!k||!k.fechaCreacion) return 0;
  var end=k.fechaCreacion+(k.diasDuracion||0)*86400000;
  return Math.floor((end-Date.now())/86400000);
}

function loadAll(){
  loadKeys(); loadLinks(); loadLogin(); loadMenu(); loadMaint(); loadUpd();
}

var MENU_KEYS=["aim","fov","fovSize","fovColor","fovRgb","antenaRojo","antenaMorada","skingAlok","antiRecord","music"];
function loadMenu(){
  api("config/v2/panel/menu").then(function(d){
    d=d||{};
    MENU_KEYS.forEach(function(k){
      var el=$("#mn-"+k); if(!el) return;
      var on = d[k]===undefined ? true : !(d[k]===false||d[k]==="off"||d[k]===0||d[k]==="0"||d[k]===false);
      el.classList.toggle("on",!!on);
    });
  }).catch(function(){
    MENU_KEYS.forEach(function(k){var el=$("#mn-"+k); if(el) el.classList.add("on");});
  });
}
MENU_KEYS.forEach(function(k){
  var el=$("#mn-"+k); if(el) el.onclick=function(){this.classList.toggle("on");};
});
$("#saveMenu").onclick=function(){
  var body={};
  MENU_KEYS.forEach(function(k){body[k]=$("#mn-"+k).classList.contains("on");});
  api("config/v2/panel/menu","PATCH",body)
    .then(function(){msg("#menuMsg","Menu publicado para todos");})
    .catch(function(e){msg("#menuMsg","Error: "+e,true);});
};

var keysCache={};
function loadKeys(){
  api("codigos").then(function(d){
    var box=$("#keyList");
    if(!d){box.innerHTML='<div class="msg">Sin keys. Genera una.</div>';keysCache={};updateStats({});return;}
    keysCache=d;
    updateStats(d);
    renderKeys();
  }).catch(function(e){$("#keyList").innerHTML='<div class="msg err">Error: '+e+'</div>';});
}

function updateStats(d){
  var total=0,act=0,ban=0,exp=0,dev=0;
  Object.keys(d||{}).forEach(function(k){
    var v=d[k]||{}; total++;
    if(v.baneado) ban++; else if(daysLeft(v)<=0) exp++; else act++;
    dev += (v.totalDispositivos||0);
  });
  $("#stTotal").textContent=total;
  $("#stActive").textContent=act;
  $("#stBan").textContent=ban;
  $("#stExp").textContent=exp;
  $("#stDev").textContent=dev;
}

function renderKeys(){
  var q=($("#search").value||"").toLowerCase();
  var f=$("#filter").value;
  var box=$("#keyList");
  var ks=Object.keys(keysCache).sort();
  var h="";
  var shown=0;
  ks.forEach(function(k){
    var v=keysCache[k]||{};
    var dl=daysLeft(v);
    var st=v.baneado?'ban':(dl<=0?'exp':'active');
    if(f!=="all" && f!==st) return;
    if(q && k.toLowerCase().indexOf(q)<0) return;
    shown++;
    var devs=Object.keys(v.dispositivos||{});
    var devHtml=devs.length?devs.map(function(id){return '<div>'+id+'</div>'}).join(''):'<div>sin dispositivos</div>';
    h+='<div class="key"><div class="k">'+k+'</div><div class="meta">'+
      (v.baneado?'<span class="tag t-ban">BANEADO</span>':(dl<=0?'<span class="tag t-exp">VENCIDA</span>':'<span class="tag t-ok">ACTIVA</span>'))+
      ' Creada: '+fmtDate(v.fechaCreacion)+'<br>Días: '+(v.diasDuracion||0)+
      ' • Restante: '+dl+'d • Dispositivos: '+(v.totalDispositivos||0)+'</div>'+
      '<div class="k-actions">'+
      '<button class="btn g" onclick="ban(\''+k+'\','+(v.baneado?0:1)+')">'+(v.baneado?"DESBANEAR":"BANEAR")+'</button>'+
      '<button class="btn g" onclick="addDays(\''+k+'\')">+30d</button>'+
      '<button class="btn g" onclick="showDevs(\''+k+'\')">DEV</button>'+
      '<button class="btn d" onclick="delKey(\''+k+'\')">BORRAR</button>'+
      '</div><div class="dev" id="dev-'+k+'">'+devHtml+'</div></div>';
  });
  if(!shown) h='<div class="msg">Sin resultados.</div>';
  box.innerHTML=h;
}
window.showDevs=function(k){var e=document.getElementById("dev-"+k);if(e)e.classList.toggle("open");};

window.ban=function(k,v){api("codigos/"+k,"PATCH",{baneado:!!v}).then(function(){loadKeys();msg("#keyMsg","Key "+k+(v?" baneada":" desbaneada"));});};
window.addDays=function(k){
  api("codigos/"+k).then(function(v){
    v=v||{};v.diasDuracion=(v.diasDuracion||0)+30;
    return api("codigos/"+k,"PATCH",{diasDuracion:v.diasDuracion});
  }).then(function(){loadKeys();msg("#keyMsg","+30 días a "+k);});
};
window.delKey=function(k){
  if(!confirm("¿Borrar la key "+k+" ?"))return;
  api("codigos/"+k,"DELETE").then(function(){loadKeys();msg("#keyMsg","Key borrada");});
};
$("#genKey").onclick=function(){
  var days=parseInt($("#newDays").value||"30",10);
  var pre=($("#newPrefix").value||"CHAMS").toUpperCase();
  var k=pre+"-"+rnd(4)+"-"+rnd(4)+"-"+rnd(4);
  var body={baneado:false,fechaCreacion:Date.now(),diasDuracion:days,dispositivos:{},totalDispositivos:0};
  api("codigos/"+k,"PUT",body).then(function(){
    msg("#keyMsg","Key creada: "+k);
    loadKeys();
  }).catch(function(e){msg("#keyMsg","Error: "+e,true);});
};
$("#reload").onclick=loadKeys;
$("#search").addEventListener("input",renderKeys);
$("#filter").addEventListener("change",renderKeys);

function loadLinks(){
  api("config/v2/panel/links").then(function(d){
    d=d||{};
    $("#lWa").value=d.whatsapp||"";
    $("#lGet").value=d.getKey||"";
  });
}
$("#saveLinks").onclick=function(){
  api("config/v2/panel/links","PATCH",{whatsapp:$("#lWa").value.trim(),getKey:$("#lGet").value.trim()})
    .then(function(){msg("#linkMsg","Links publicados");})
    .catch(function(e){msg("#linkMsg","Error: "+e,true);});
};

function loadMaint(){
  api("config/v2").then(function(d){
    d=d||{};
    var on=!!d.mantenimientoActivo;
    $("#tgMaint").classList.toggle("on",on);
    $("#mMsg").value=d.mensajeMantenimiento||"El sistema está en mantenimiento, vuelve más tarde.";
    $("#uVer").value=d.versionMinima||4;
    $("#uMsg").value=d.mensajeActualizar||"Hay una nueva versión del panel. Actualiza para seguir usando.";
    var sv=$("#sesVer"); if(sv) sv.value=d.sesionVersion||0;
  });
}
$("#tgMaint").onclick=function(){this.classList.toggle("on");};
$("#saveMaint").onclick=function(){
  var on=$("#tgMaint").classList.contains("on");
  api("config/v2","PATCH",{mantenimientoActivo:on,mensajeMantenimiento:$("#mMsg").value})
    .then(function(){msg("#maintMsg",on?"Mantenimiento ACTIVADO":"Mantenimiento desactivado");})
    .catch(function(e){msg("#maintMsg","Error: "+e,true);});
};

function loadUpd(){
  api("config/v2").then(function(d){
    d=d||{};
    $("#uVer").value=d.versionMinima||4;
    $("#uMsg").value=d.mensajeActualizar||"Hay una nueva versión del panel. Actualiza para seguir usando.";
    var sv=$("#sesVer"); if(sv) sv.value=d.sesionVersion||0;
  });
}
$("#saveUpd").onclick=function(){
  api("config/v2","PATCH",{versionMinima:parseInt($("#uVer").value||"4",10),mensajeActualizar:$("#uMsg").value})
    .then(function(){msg("#updMsg","Update publicado");})
    .catch(function(e){msg("#updMsg","Error: "+e,true);});
};

$("#forceReval").onclick=function(){
  api("config/v2").then(function(d){
    d=d||{};
    var nv=parseInt(d.sesionVersion||0,10)+1;
    return api("config/v2","PATCH",{sesionVersion:nv}).then(function(){
      var sv=$("#sesVer"); if(sv) sv.value=nv;
      msg("#revalMsg","Revalidacion forzada (v"+nv+")");
    });
  }).catch(function(e){msg("#revalMsg","Error: "+e,true);});
};
$("#repairJson").onclick=function(){
  api("config/v2").then(function(d){
    d=d||{};
    var panel=d.panel||{};
    var links=panel.links||{};
    var body={
      mantenimientoActivo: d.mantenimientoActivo===undefined?false:!!d.mantenimientoActivo,
      mensajeMantenimiento: d.mensajeMantenimiento||"El sistema está en mantenimiento, vuelve más tarde.",
      versionMinima: d.versionMinima===undefined?7:d.versionMinima,
      mensajeActualizar: d.mensajeActualizar||"Hay una nueva versión del panel. Actualiza para seguir usando.",
      sesionVersion: d.sesionVersion||0,
      panel: {
        links: {
          whatsapp: links.whatsapp||"https://wa.me/000000000",
          getKey: links.getKey||"https://wa.me/000000000"
        },
        menu: (function(){
          var m=panel.menu||{}, out={};
          ["aim","fov","fovSize","fovColor","fovRgb","antenaRojo","antenaMorada","skingAlok","antiRecord","music"].forEach(function(k){
            out[k]= m[k]===undefined?true:!!m[k];
          });
          return out;
        })(),
        login: panel.login||{titulo:"CHAMS",vip:"VIP",subtitulo:"PREMIUM ACCESS",color:"#e11d2a"}
      }
    };
    return api("config/v2","PATCH",body).then(function(){
      msg("#repairMsg","JSON reparado correctamente");
      loadMenu(); loadMaint(); loadLinks(); loadLogin();
    });
  }).catch(function(e){msg("#repairMsg","Error: "+e,true);});
};

/* ---------------- login preview ---------------- */
function pvUpdate(){
  var c=$("#lgColor").value||"#e11d2a";
  $("#pv").style.setProperty("--c",c);
  var n=$("#lgName").value||"CHAMS";
  var v=$("#lgVip").value||"VIP";
  $("#pvName").textContent=n;
  $("#pvVip").textContent=v;
  $("#pvSub").textContent=$("#lgSub").value||"PREMIUM ACCESS";
  var lg=$("#lgLogo").value.trim();
  var img=$("#pvLogo");
  if(lg){img.src=lg;img.classList.add("show");}else{img.removeAttribute("src");img.classList.remove("show");}
}
["lgLogo","lgName","lgVip","lgSub","lgColor"].forEach(function(id){
  var e=$("#"+id); if(e){e.addEventListener("input",pvUpdate);e.addEventListener("change",pvUpdate);}
});
function loadLogin(){
  api("config/v2/panel/login").then(function(d){
    d=d||{};
    $("#lgLogo").value=d.logo||"";
    $("#lgName").value=d.titulo||"CHAMS";
    $("#lgVip").value=d.vip||"VIP";
    $("#lgSub").value=d.subtitulo||"PREMIUM ACCESS";
    $("#lgColor").value=d.color||"#e11d2a";
    pvUpdate();
  }).catch(function(){pvUpdate();});
}
$("#saveLogin").onclick=function(){
  var body={
    logo:$("#lgLogo").value.trim(),
    titulo:$("#lgName").value.trim(),
    vip:$("#lgVip").value.trim(),
    subtitulo:$("#lgSub").value.trim(),
    color:$("#lgColor").value
  };
  api("config/v2/panel/login","PATCH",body)
    .then(function(){msg("#loginCfgMsg","Login publicado");})
    .catch(function(e){msg("#loginCfgMsg","Error: "+e,true);});
};
pvUpdate();

if(isLogged()) showApp();
