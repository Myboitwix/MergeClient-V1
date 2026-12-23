let settings;
const $ = id => document.getElementById(id);
const toast = msg => { const el=$('toast'); el.textContent=msg; el.classList.add('show'); clearTimeout(toast.t); toast.t=setTimeout(()=>el.classList.remove('show'),2600); };
const save = () => window.merge.saveSettings(settings);
const safe = s => String(s ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));

const FALLBACK_APP_VERSION='1.1.15';
const shaderWallpapers=[
 'https://cdn.modrinth.com/data/9CqVayvc/images/ed4a3fd9fdd48f2fba5dbde56b87668a8425884d.png',
 'https://cdn.modrinth.com/data/Q1vvjJYV/images/6196a455f84be3071fd99b4dc182694be0e30343.jpeg',
 'https://cdn.modrinth.com/data/MsBvnoS0/images/d5fb7d2411f03990e513d26c2e26d01d2348a067.png',
 'https://i0.wp.com/shadersmods.com/wp-content/uploads/2017/10/bsl-shaders-7.png?fit=1200%2C675&ssl=1',
 'https://i0.wp.com/shadersmods.com/wp-content/uploads/2016/12/capttatsus-bsl-shaders-mod-1.jpg?ssl=1'
];
function applyShaderWallpaper(index){
 const wall=$('wallpaper')||document.querySelector('.wallpaper');
 if(!wall)return;
 const url=shaderWallpapers[((index||0)%shaderWallpapers.length+shaderWallpapers.length)%shaderWallpapers.length];
 const probe=new Image();
 probe.onload=()=>{wall.style.backgroundImage=`url("${url}")`;};
 probe.onerror=()=>console.warn('Shader wallpaper unavailable; keeping fallback background.');
 probe.src=url;
}

function renderActivity(){
  const host=$('activity-list');
  if(!host) return;
  const items=(Array.isArray(settings?.activity)?settings.activity:[])
    .filter(item=>item && item.sessionId && item.startedAt)
    .sort((a,b)=>(b.startedAt||0)-(a.startedAt||0));
  host.innerHTML=items.length?items.slice(0,8).map(item=>`<div class="activity-item"><i class="activity-dot"></i><div class="activity-copy"><b>${safe(item.title||'Minecraft session')}</b><small>${safe(item.detail||'')}</small></div><time>${safe(item.time||'')}</time></div>`).join(''):'<div class="empty-state activity-empty">No Minecraft play sessions yet. Join a server or enter a singleplayer world.</div>';
}
$('clear-activity')?.addEventListener('click',async()=>{settings.activity=[];renderActivity();await save();toast('Play session history cleared')});

function compareVersions(a,b){
 const parse=value=>String(value||'').replace(/^v/i,'').split('.').slice(0,3).map(part=>Number.parseInt(part,10)||0);
 const aa=parse(a),bb=parse(b);
 for(let i=0;i<3;i++){if(aa[i]!==bb[i])return aa[i]-bb[i];}
 return 0;
}
function sectionsFromReleaseBody(body){
 const known=/^(added|new|features|fixed|fixes|changed|improved|improvements|removed|security|notes|what'?s changed)$/i;
 const sections=[];let current={title:'Release notes',items:[]};
 for(const raw of String(body||'').split(/\r?\n/)){
  const line=raw.trim();if(!line)continue;
  const heading=line.replace(/^#{1,5}\s*/,'').replace(/[:：]$/,'').trim();
  if((/^#{1,5}\s/.test(line)||(/^\*\*.+\*\*$/.test(line))||known.test(heading))&&known.test(heading.replace(/^\*\*|\*\*$/g,''))){
   if(current.items.length)sections.push(current);
   current={title:heading.replace(/^\*\*|\*\*$/g,''),items:[]};continue;
  }
  const item=line.replace(/^[-*+]\s+/,'').replace(/^\d+[.)]\s+/,'').trim();
  if(item)current.items.push(item);
 }
 if(current.items.length)sections.push(current);
 return sections.length?sections:[{title:'Release notes',items:['No detailed patch notes were published for this release.']}];
}
function renderPatchNotes(notes,version){
 const host=$('patch-notes-content');if(!host)return;
 const sections=Array.isArray(notes?.sections)?notes.sections:sectionsFromReleaseBody(notes?.body||'');
 $('patch-notes-version').textContent=version?`v${String(version).replace(/^v/i,'')}`:'Current build';
 host.innerHTML=sections.map(section=>`<section class="patch-section"><h4>${safe(section.title||'Changes')}</h4><ul>${(section.items||[]).map(item=>`<li>${safe(item)}</li>`).join('')}</ul></section>`).join('')||'<div class="empty-state">No patch notes available.</div>';
}
async function loadPatchNotes(){
 const fallbackNotes={version:FALLBACK_APP_VERSION,sections:[{title:'Added',items:['Live Minecraft version catalogue.','Popular Modrinth discovery on page open.','Fresh genuine shader wallpaper on every launcher start.']},{title:'Fixed',items:['Version and patch-note fallback rendering.','Responsive player preview sizing.']},{title:'Changed',items:['Cleaner home screen and calmer background.']}]};
 try{
  const info=await window.merge.getAppInfo();
  const appVersion=info?.version||FALLBACK_APP_VERSION;
  $('app-version').textContent=`v${appVersion}`;
  $('footer-version').textContent=`v${appVersion}`;
  if(info.notes)renderPatchNotes(info.notes,info.notes.version||appVersion);
  else renderPatchNotes({sections:[{title:'Release notes',items:['No bundled patch notes were found for this build.']}]},appVersion);
  try{
   const release=await window.merge.getLatestReleaseInfo();
   if(release?.tag_name&&compareVersions(release.tag_name,appVersion)===0&&release.body){
    renderPatchNotes({body:release.body},release.tag_name);
   }
  }catch(error){console.info('Using bundled patch notes; latest GitHub notes unavailable:',error.message);}
 }catch(error){console.warn('Could not load build information:',error);$('app-version').textContent=`v${FALLBACK_APP_VERSION}`;$('footer-version').textContent=`v${FALLBACK_APP_VERSION}`;renderPatchNotes(fallbackNotes,FALLBACK_APP_VERSION);}
}
const updateButton=$('update-button');
window.merge.onUpdateStatus?.(status=>{
 if(status?.status==='available'){
  updateButton.hidden=false;
  $('update-button-label').textContent=`Update to ${String(status.version||'new version').replace(/^v/i,'')}`;
  updateButton.dataset.available='true';
 }else if(status?.status==='installing'){
  updateButton.disabled=true;$('update-button-label').textContent='Preparing update…';
 }else if(status?.status==='error')toast(`Update check unavailable: ${status.message}`);
});
updateButton?.addEventListener('click',async()=>{
 if(updateButton.disabled)return;
 updateButton.disabled=true;$('update-button-label').textContent='Downloading…';
 let result;
 try{result=await window.merge.installUpdate();}catch(error){result={status:'error',error:error?.message||String(error)};}
 if(result?.status!=='installing'){
  updateButton.disabled=false;$('update-button-label').textContent='Retry update';
  if(result?.error)toast(`Update failed: ${result.error}`);
 }
});
let skinViewer = null;
let skinViewerReady = null;
async function ensureSkinViewer(){
  if(skinViewer) return skinViewer;
  if(!skinViewerReady) skinViewerReady=(async()=>{
    const { SkinViewer } = await import('https://cdn.jsdelivr.net/npm/skinview3d@3.4.1/+esm');
    const canvas=$('hero-skin-view');
    const stage=$('avatar-stage');const initialWidth=Math.max(220,stage.clientWidth||320);const initialHeight=Math.max(240,stage.clientHeight||300);const viewer=new SkinViewer({canvas,width:initialWidth,height:initialHeight,skin:'https://mc-heads.net/skin/Steve'});
    if(window.ResizeObserver){const resizeObserver=new ResizeObserver(entries=>{const rect=entries[0]?.contentRect;if(rect&&rect.width>0&&rect.height>0)viewer.setSize(Math.round(rect.width),Math.round(rect.height));});resizeObserver.observe(stage);stage._skinResizeObserver=resizeObserver;}
    viewer.controls.enableRotate=true;
    viewer.controls.enableZoom=false;
    viewer.controls.enablePan=false;
    viewer.controls.rotateSpeed=0.9;
    viewer.autoRotate=false;
    viewer.zoom=0.82;
    viewer.camera.position.set(28,20,42);
    viewer.camera.lookAt(0,16,0);
    skinViewer=viewer;
    canvas.style.cursor='grab';
    canvas.addEventListener('pointerdown',()=>{canvas.style.cursor='grabbing'});
    window.addEventListener('pointerup',()=>{canvas.style.cursor='grab'});
    return viewer;
  })().catch(error=>{console.warn('3D skin preview unavailable:',error);$('hero-skin-view').style.display='none';$('hero-skin').style.display='block';return null;});
  return skinViewerReady;
}
async function skin(name){
  const n=encodeURIComponent(name || 'Steve');
  $('hero-skin').src=`https://mc-heads.net/body/${n}/220`;
  const viewer=await ensureSkinViewer();
  if(viewer){
    $('hero-skin-view').style.display='block';$('hero-skin').style.display='none';
    try{await viewer.loadSkin(`https://mc-heads.net/skin/${n}`);}catch(error){console.warn('Could not load player skin:',error);$('hero-skin-view').style.display='none';$('hero-skin').style.display='block';}
  }
}
function refreshAccount(){const a=settings.accounts.find(x=>x.name===settings.selectedAccount)||settings.accounts[0]||{name:'Player',type:'offline'};settings.selectedAccount=a.name;$('hero-name').textContent=a.name;$('profile-edit-name').value=a.type==='offline'?a.name:'';$('profile-edit-name').disabled=a.type==='microsoft';$('profile-edit-name').placeholder=a.type==='microsoft'?'Managed by Microsoft':'Player name';skin(a.name);renderAccounts();}
function navigate(page){document.querySelectorAll('.page').forEach(p=>p.classList.toggle('show',p.id===`page-${page}`));document.querySelectorAll('.tab').forEach(t=>t.classList.toggle('active',t.dataset.page===page));}
document.querySelectorAll('.tab').forEach(b=>b.addEventListener('click',()=>navigate(b.dataset.page)));document.querySelectorAll('[data-goto]').forEach(b=>b.addEventListener('click',()=>navigate(b.dataset.goto)));
$('minimize').onclick=()=>window.merge.minimize();$('close').onclick=()=>window.merge.close();
const versionArtwork={
 '26.3-sulfur.jpg':'https://www.minecraft.net/content/dam/minecraftnet/games/minecraft/key-art/Vanilla-PMP_Carousel-Card_SGD-26_1280x720.jpg?v=1780489724215',
 '1.21-tricky-trials.jpg':'https://www.minecraft.net/content/dam/minecraftnet/games/minecraft/key-art/Tricky-Trials_Carousel-A_Ominous-Trials_1280x768.jpg?v=1718381292225',
 '1.20-trails-tales.jpg':'https://www.minecraft.net/content/dam/minecraftnet/games/minecraft/key-art/Vanilla-PMP_Collection-Carousel-0_Trails-and-Tales_1280x768.jpg?v=1720769521512',
 '1.19-wild.jpg':'https://www.minecraft.net/content/dam/minecraftnet/games/minecraft/key-art/Vanilla-PMP_Collection-Carousel-0_The-Wild-Update_1280x768.jpg?v=1720769521148',
 '1.18-caves-cliffs.jpg':'https://www.minecraft.net/content/dam/minecraftnet/games/minecraft/key-art/Vanilla-PMP_Collection-Carousel-0_Caves-and-Cliffs_1280x768.jpg?v=1720769519775',
 '1.16-nether.jpg':'https://www.minecraft.net/content/dam/minecraftnet/games/minecraft/key-art/Vanilla-PMP_Collection-Carousel-0_Nether-Update_1280x768.jpg?v=1720769517985',
 '1.14-village-pillage.jpg':'https://www.minecraft.net/content/dam/minecraftnet/games/minecraft/key-art/Vanilla-PMP_Collection-Carousel-0_Village-and-Pillage_1280x768.jpg?v=1720769519078',
 '1.13-aquatic.jpg':'https://www.minecraft.net/content/dam/minecraftnet/games/minecraft/key-art/Vanilla-PMP_Collection-Carousel-0_Update-Aquatic_1280x768.jpg?v=1720769518511',
 '1.12-world-of-color.jpg':'https://www.minecraft.net/content/dam/minecraftnet/games/minecraft/key-art/Vanilla-PMP_Collection-Carousel-0_Buzzy-Bees_1280x768.jpg?v=1720769519332',
 'legacy-survival.jpg':'https://www.minecraft.net/content/dam/minecraftnet/games/minecraft/screenshots/EXPLORE_PDPScreenshotRefresh2024_multipleBiomes_01.png?v=1720766886232',
 '1.9-combat.jpg':'https://www.minecraft.net/content/dam/minecraftnet/games/minecraft/screenshots/SURVIVE.png?v=1720766886034',
 '1.8-bountiful.jpg':'https://www.minecraft.net/content/dam/minecraftnet/games/minecraft/screenshots/PLAYTOGETHERPDPScreenshotRefresh2024_exitingPortal_01.png?v=1720766886887'
};
const versions=[
 ['1.20.6','Trails & Tales','1.20-trails-tales.jpg','TRAILS'],['1.20.4','Trails & Tales','1.20-trails-tales.jpg','TRAILS'],
 ['1.19.4','The Wild Update','1.19-wild.jpg','WILD'],['1.18.2','Caves & Cliffs','1.18-caves-cliffs.jpg','CAVES'],['1.17.1','Caves & Cliffs','1.18-caves-cliffs.jpg','CLIFFS'],
 ['1.16.5','Nether Update','1.16-nether.jpg','NETHER'],['1.15.2','Buzzy Bees','1.12-world-of-color.jpg','BEES'],['1.14.4','Village & Pillage','1.14-village-pillage.jpg','VILLAGE'],
 ['1.13.2','Update Aquatic','1.13-aquatic.jpg','AQUATIC'],['1.12.2','World of Color','1.12-world-of-color.jpg','COLOR'],['1.11.2','Exploration Update','legacy-survival.jpg','EXPLORE'],['1.10.2','Frostburn Update','legacy-survival.jpg','FROSTBURN'],
 ['1.9.4','Combat Update','1.9-combat.jpg','COMBAT'],['1.8.9','Bountiful Update','1.8-bountiful.jpg','BOUNTIFUL'],['1.8.8','Bountiful Update','1.8-bountiful.jpg','CLASSIC PVP']
];
let expandedVersionFamily = false;
let expanded26Family = false;
let liveReleaseVersions = [];
const patchVersions = Array.from({length:11},(_,i)=>`1.21.${11-i}`);
const patch26Versions = ['26.3','26.2','26.1'];
function pvpVersionNote(version){
 const v=String(version||'');
 if(/^1\.21\.(?:[1-9]|1[01])$/.test(v)) return 'Exact-version Fabric PvP target';
 if(/^26\.[123]$/.test(v)) return 'Exact-version Fabric PvP build · Java 25';
 if(v==='1.8.9') return 'Legacy PvP port pending · Java 8';
 return 'Vanilla launch · PvP build not packaged';
}
function familyMarkup(label, versionsList, open, selected, artwork, description, familyKey){
 const latest=versionsList[0]||label;
 return `<div class="version-family ${selected?'selected':''} ${open?'expanded':''}" data-family="${familyKey}"><div class="version-card family-parent"><div class="version-art"><img class="version-bg" src="${artwork}" loading="lazy" decoding="async" alt="" onerror="this.remove()"><div class="art-label">${safe(latest)}</div><span class="family-chevron">⌄</span></div><div class="version-info"><b>Minecraft ${label}</b><small>${versionsList.length} patch versions · ${description}</small></div></div>${open?`<div class="version-patch-menu">${versionsList.map(v=>`<button type="button" class="version-patch ${settings.version===v?'selected':''}" data-patch="${safe(v)}">${safe(v)}${settings.version===v?'<span>✓</span>':''}</button>`).join('')}</div>`:''}</div>`;
}
function renderVersions(){
 const versions121=liveReleaseVersions.filter(v=>/^1\.21\.\d+$/.test(v)).sort((a,b)=>compareVersions(b,a));
 const versions26=liveReleaseVersions.filter(v=>/^26\.\d+$/.test(v)).sort((a,b)=>compareVersions(b,a));
 const v121=versions121.length?versions121:patchVersions;
 const v26=versions26.length?versions26:patch26Versions;
 const family121=familyMarkup('1.21.x',v121,expandedVersionFamily||/^1\.21\./.test(settings.version),/^1\.21\./.test(settings.version),versionArtwork['1.21-tricky-trials.jpg'],'Fabric PvP builds','1.21');
 const family26=familyMarkup('26.x',v26,expanded26Family||/^26\./.test(settings.version),/^26\./.test(settings.version),versionArtwork['26.3-sulfur.jpg'],'26.x compatibility builds','26');
 const cards=versions.map(([v,desc,img,label])=>`<div class="version-card ${settings.version===v?'selected':''}" data-version="${v}"><div class="version-art"><img class="version-bg" src="${versionArtwork[img]}" loading="lazy" decoding="async" alt="" onerror="this.remove()"><div class="art-label">${label}</div></div><div class="version-info"><b>${v}</b><small>${desc} · ${pvpVersionNote(v)}</small></div></div>`).join('');
 $('version-grid').innerHTML=family121+family26+cards;
}
$('version-grid').addEventListener('click',e=>{
 const patch=e.target.closest('[data-patch]');
 if(patch){settings.version=patch.dataset.patch;expandedVersionFamily=patch.dataset.patch.startsWith('1.21.');expanded26Family=patch.dataset.patch.startsWith('26.');renderVersions();updateVersion();save();toast(`Selected Minecraft ${settings.version}`);return;}
 const family=e.target.closest('[data-family]');
 if(family){if(family.dataset.family==='1.21')expandedVersionFamily=!expandedVersionFamily;else expanded26Family=!expanded26Family;renderVersions();return;}
 const card=e.target.closest('[data-version]');
 if(!card)return;
 settings.version=card.dataset.version;renderVersions();updateVersion();save();toast(`Selected Minecraft ${settings.version}`);
});
async function loadMinecraftVersions(){
 try{const data=await window.merge.getMinecraftVersions();liveReleaseVersions=data.map(item=>item.id).filter(id=>/^1\.21\.\d+$/.test(id)||/^26\.\d+$/.test(id));}
 catch(error){console.warn('Using bundled Minecraft version list:',error.message);liveReleaseVersions=[...patchVersions,...patch26Versions];}
 renderVersions();
}
function updateVersion(){
 $('selected-version').textContent=`${settings.version} · ${pvpVersionNote(settings.version)}`;
 refreshPvpStatus();
}
async function refreshPvpStatus(){
 try{
  const status=await window.merge.pvpStatus(settings.version);
  if($('pvp-status')) $('pvp-status').textContent=status.reason;
  if($('install-pvp')) { $('install-pvp').disabled=!status.available; $('install-pvp').title=status.reason; }
 }catch(error){
  if($('pvp-status')) $('pvp-status').textContent=`Could not check PvP build: ${error.message||error}`;
  if($('install-pvp')) $('install-pvp').disabled=true;
 }
}
function renderAccounts(){
 $('account-list').innerHTML=settings.accounts.map(a=>`<div class="saved-account"><img src="https://mc-heads.net/avatar/${encodeURIComponent(a.name)}/40" alt=""><span>${safe(a.name)}<small>${a.type==='microsoft'?'Microsoft account':'Offline account'}${settings.selectedAccount===a.name?' · Active':''}</small></span><button data-select="${safe(a.name)}">${settings.selectedAccount===a.name?'Active':'Use'}</button><button data-remove="${safe(a.name)}">×</button></div>`).join('')||'<div class="empty-state">No accounts yet.</div>';
 document.querySelectorAll('[data-select]').forEach(b=>b.onclick=()=>{settings.selectedAccount=b.dataset.select;refreshAccount();save()});
 document.querySelectorAll('[data-remove]').forEach(b=>b.onclick=async()=>{
  if(settings.accounts.length<2)return toast('Keep at least one account.');
  const account=settings.accounts.find(item=>item.name===b.dataset.remove);
  if(account?.type==='microsoft'&&account.uuid){try{await window.merge.forgetMicrosoftAccount(account.uuid)}catch(error){console.warn('Could not remove encrypted Microsoft token:',error)}}
  settings.accounts=settings.accounts.filter(a=>a.name!==b.dataset.remove);
  if(settings.selectedAccount===b.dataset.remove)settings.selectedAccount=settings.accounts[0].name;
  refreshAccount();await save();
 });
}
$('ms-login').onclick=async()=>{
 const button=$('ms-login');button.disabled=true;button.textContent='Opening Microsoft…';$('ms-note').textContent='Complete sign-in in the Microsoft window. MergeClient will then verify your Xbox and Minecraft profile.';
 try{
  const profile=await window.merge.signInMicrosoft();
  const existing=settings.accounts.find(account=>account.uuid===profile.uuid||account.name.toLowerCase()===profile.name.toLowerCase());
  if(existing){existing.name=profile.name;existing.uuid=profile.uuid;existing.type='microsoft';}
  else settings.accounts.push({name:profile.name,uuid:profile.uuid,type:'microsoft'});
  settings.selectedAccount=profile.name;refreshAccount();await save();
  $('ms-note').textContent=profile.message;toast(`Microsoft account connected: ${profile.name}`);
 }catch(error){
  const message=error?.message||String(error);$('ms-note').textContent=`Microsoft sign-in failed: ${message}`;toast(`Microsoft sign-in failed: ${message}`);
 }finally{button.disabled=false;button.textContent='Sign in with Microsoft'}
};
function renderInstalled(){const mods=settings.mods||[];$('mod-count').textContent=mods.length;$('installed-mods').innerHTML=mods.length?mods.map((m,i)=>`<div class="installed-item"><span>${safe(m.title||m.filename||m.id)}</span><input class="toggle" type="checkbox" data-mod="${i}" ${m.enabled!==false?'checked':''}><button class="subtle" data-delmod="${i}">×</button></div>`).join(''):'<div class="empty-state">No installed mods saved yet. Download mods from Modrinth.</div>';document.querySelectorAll('[data-mod]').forEach(el=>el.onchange=async()=>{const m=mods[+el.dataset.mod];try{m.path=await window.merge.toggleFile(m.path,el.checked,'mod');m.enabled=el.checked;await save();toast(el.checked?'Mod enabled':'Mod disabled')}catch(e){el.checked=!el.checked;toast(e.message)}});document.querySelectorAll('[data-delmod]').forEach(el=>el.onclick=async()=>{const m=mods[+el.dataset.delmod];try{await window.merge.removeFile(m.path);mods.splice(+el.dataset.delmod,1);renderInstalled();save()}catch(e){toast(e.message)}});const packs=settings.packs||[];$('installed-packs').innerHTML=packs.length?packs.map((p,i)=>`<div class="installed-item"><span>${safe(p.title||p.filename)}</span><input class="toggle" type="checkbox" data-pack="${i}" ${p.enabled!==false?'checked':''}></div>`).join(''):'<div class="empty-state">No resource packs installed through this launcher yet.</div>';document.querySelectorAll('[data-pack]').forEach(el=>el.onchange=async()=>{const p=packs[+el.dataset.pack];try{p.path=await window.merge.toggleFile(p.path,el.checked,'resourcepack');p.enabled=el.checked;await save();toast(el.checked?'Pack enabled':'Pack disabled')}catch(e){el.checked=!el.checked;toast(e.message)}});}
async function search(type){const q=$(type==='mod'?'mod-search':'pack-search').value.trim();const target=$(type==='mod'?'mod-results':'pack-results');target.innerHTML='<div class="empty-state">Searching Modrinth…</div>';try{const data=await window.merge.search(q,type);target.innerHTML=data.hits.length?data.hits.map(p=>`<div class="result-card"><img src="${safe(p.icon_url||'')}" onerror="this.style.visibility='hidden'"><div class="result-info"><b>${safe(p.title)}</b><p>${safe(p.description)}</p><small>↓ ${Number(p.downloads||0).toLocaleString()} downloads</small></div><button class="install-btn" data-install="${safe(p.project_id)}" data-title="${safe(p.title)}" data-type="${type}">Add</button></div>`).join(''):'<div class="empty-state">No results. Try a different search.</div>';document.querySelectorAll('[data-install]').forEach(b=>b.onclick=async()=>{b.disabled=true;b.textContent='…';try{const result=await window.merge.install(b.dataset.install,b.dataset.type,settings.version);const list=b.dataset.type==='mod'?settings.mods:settings.packs;list.push({id:b.dataset.install,title:b.dataset.title,filename:result.filename,path:result.path,enabled:true});await save();renderInstalled();b.textContent='Added';toast(`Downloaded ${result.filename}`)}catch(e){b.disabled=false;b.textContent='Retry';toast(e.message)}});}catch(e){target.innerHTML=`<div class="empty-state">Could not reach Modrinth: ${safe(e.message)}</div>`}}
$('mod-search-btn').onclick=()=>search('mod');$('pack-search-btn').onclick=()=>search('resourcepack');document.querySelectorAll('[data-quick-mod]').forEach(b=>b.onclick=()=>{$('mod-search').value=b.dataset.quickMod;navigate('mods');search('mod')});$('mod-search').addEventListener('keydown',e=>{if(e.key==='Enter')search('mod')});$('pack-search').addEventListener('keydown',e=>{if(e.key==='Enter')search('resourcepack')});
function renderInstalledModpacks(){
 const host=$('installed-modpacks');if(!host)return;
 const packs=Array.isArray(settings.modpacks)?settings.modpacks:[];
 host.innerHTML=packs.length?packs.map((pack,i)=>`<div class="installed-item"><span>${safe(pack.title||pack.filename)}</span><button class="subtle" data-remove-modpack="${i}" type="button">Remove</button></div>`).join(''):'<div class="empty-state">No modpacks downloaded yet.</div>';
 host.querySelectorAll('[data-remove-modpack]').forEach(button=>button.onclick=async()=>{const index=Number(button.dataset.removeModpack),pack=packs[index];try{await window.merge.removeFile(pack.path);packs.splice(index,1);await save();renderInstalledModpacks();toast('Modpack removed')}catch(error){toast(error.message||String(error))}});
}
async function searchModpacks(){
 const query=$('modpack-search').value.trim(),target=$('modpack-results');target.innerHTML='<div class="empty-state">Searching Modrinth…</div>';
 try{const data=await window.merge.search(query,'modpack');target.innerHTML=data.hits?.length?data.hits.map(pack=>`<div class="result-card"><img src="${safe(pack.icon_url||'')}" onerror="this.style.visibility='hidden'"><div class="result-info"><b>${safe(pack.title)}</b><p>${safe(pack.description)}</p><small>↓ ${Number(pack.downloads||0).toLocaleString()} downloads</small></div><button class="install-btn" data-install-modpack="${safe(pack.project_id)}" data-title="${safe(pack.title)}">Download</button></div>`).join(''):'<div class="empty-state">No modpacks found. Try another search.</div>';
 target.querySelectorAll('[data-install-modpack]').forEach(button=>button.onclick=async()=>{button.disabled=true;button.textContent='…';try{const result=await window.merge.install(button.dataset.installModpack,'modpack',settings.version);settings.modpacks=Array.isArray(settings.modpacks)?settings.modpacks:[];settings.modpacks.push({id:button.dataset.installModpack,title:button.dataset.title,filename:result.filename,path:result.path});await save();renderInstalledModpacks();button.textContent='Downloaded';toast(`Downloaded ${result.filename}`)}catch(error){button.disabled=false;button.textContent='Retry';toast(error.message||String(error))}});
 }catch(error){target.innerHTML=`<div class="empty-state">Could not reach Modrinth: ${safe(error.message||error)}</div>`}
}
$('modpacks-toggle').addEventListener('click',()=>{const panel=$('modpacks-panel'),open=panel.hidden;panel.hidden=!open;$('modpacks-toggle').setAttribute('aria-expanded',String(open));if(open){renderInstalledModpacks();if(!$('modpack-results').dataset.loaded){$('modpack-results').dataset.loaded='true';searchModpacks()}}});
$('modpack-search-btn').onclick=searchModpacks;$('modpack-search').addEventListener('keydown',event=>{if(event.key==='Enter')searchModpacks()});

$('launch').onclick=async()=>{const b=$('launch');b.disabled=true;b.innerHTML='<span>◌</span> PREPARING…';$('launch-status').textContent='Starting Minecraft…';try{const result=await window.merge.launch({account:settings.selectedAccount,version:settings.version});$('launch-status').textContent=result.pvpMessage|| (result.pvpMod?'Minecraft started with MergeClient PvP.':'Minecraft started without the MergeClient PvP mod.');settings.successfulGameLaunches=(settings.successfulGameLaunches||0)+1;await save();toast(result.pvpMessage||'Minecraft started.')}catch(e){$('launch-status').textContent=`Launch failed: ${e}`;toast(`Launch failed: ${e}`)}finally{b.disabled=false;b.innerHTML='<span>▶</span> PLAY NOW'}};
let activeServerSession=null;
let sessionRefreshHandle=null;
const formatPlayDuration=ms=>{const total=Math.max(0,Math.floor(ms/1000));const h=Math.floor(total/3600),m=Math.floor((total%3600)/60),sec=total%60;return h?`${h}h ${m}m`:m?`${m}m ${sec}s`:`${sec}s`};
function refreshSessionActivity(){
 if(!activeServerSession)return;
 const elapsed=Date.now()-activeServerSession.startedAt;
 const item=settings.activity?.find(x=>x.sessionId===activeServerSession.id);
 if(item){item.detail=`${activeServerSession.kind==='world'?'World':'Server'} · ${formatPlayDuration(elapsed)} · playing`;renderActivity();}
}
async function finishServerSession(reason='session ended'){
 if(!activeServerSession)return;
 const session=activeServerSession;activeServerSession=null;
 if(sessionRefreshHandle){clearInterval(sessionRefreshHandle);sessionRefreshHandle=null;}
 const duration=Date.now()-session.startedAt;
 const item=settings.activity?.find(x=>x.sessionId===session.id);
 if(item){item.detail=`${session.kind==='world'?'World':'Server'} · ${formatPlayDuration(duration)} · ${reason}`;item.endedAt=Date.now();renderActivity();try{await save()}catch(error){console.warn('Could not save Minecraft play session:',error)}}
}
async function startPlaySession(kind,name){
 const cleanName=String(name||'').trim()||(kind==='world'?'Singleplayer world':'Minecraft server');
 if(activeServerSession&&activeServerSession.name===cleanName&&activeServerSession.kind===kind)return;
 if(activeServerSession)await finishServerSession('switched session');
 const now=Date.now();
 activeServerSession={id:`${now}-${Math.random().toString(36).slice(2,8)}`,kind,name:cleanName,startedAt:now};
 settings.activity=Array.isArray(settings.activity)?settings.activity:[];settings.modpacks=Array.isArray(settings.modpacks)?settings.modpacks:[];
 settings.activity.unshift({sessionId:activeServerSession.id,kind,title:kind==='world'?`World: ${cleanName}`:`Server: ${cleanName}`,detail:`${kind==='world'?'World':'Server'} · 0s · playing`,time:new Date(now).toLocaleTimeString([], {hour:'2-digit',minute:'2-digit'}),startedAt:now});
 settings.activity=settings.activity.slice(0,30);renderActivity();await save();
 sessionRefreshHandle=setInterval(refreshSessionActivity,10000);
}
async function handleGameLog(line){
 const value=String(line||'');
 const serverJoin=value.match(/(?:Connecting to|Connected to)\s+([^,\s]+)/i);
 const isIntegratedStart=/(?:Starting integrated minecraft server|Starting integrated server|IntegratedServer.*(?:start|started))/i.test(value);
 if(serverJoin){
  const server=serverJoin[1].replace(/[.:]+$/,'').replace(/^\//,'');
  await startPlaySession('server',server);
  return;
 }
 if(isIntegratedStart){
  const worldName=await window.merge.getLatestWorldName(settings.gameDir||'');
  await startPlaySession('world',worldName||'Singleplayer world');
  return;
 }
 if(/(?:Disconnecting from|Disconnected from server|Connection lost|Stopping integrated server|Stopping the server|Stopping!|Saving and pausing game)/i.test(value)){
  await finishServerSession('session ended');
 }
}
window.merge.onAccountSelected?.(account=>{if(!account?.name)return;settings.selectedAccount=account.name;refreshAccount();toast(`${account.name} selected for next launch`)});
window.merge.onLog(handleGameLog);
window.merge.onClosed(async code=>{await finishServerSession('game closed');$('launch-status').textContent=`Minecraft closed · exit code ${code}`});
document.querySelectorAll('[data-copy]').forEach(b=>b.onclick=async()=>{try{await navigator.clipboard.writeText(b.dataset.copy);toast('Server address copied')}catch{toast(b.dataset.copy)}});
$('set-custom').onclick=()=>{const v=$('custom-version').value.trim();if(!/^\d+\.\d+(\.\d+)?(-[\w.-]+)?$/.test(v))return toast('Enter a valid version ID.');settings.version=v;renderVersions();updateVersion();save();toast(`Selected ${v}`)};
$('choose-dir').onclick=async()=>{const p=await window.merge.chooseFolder();if(p){settings.gameDir=p;$('game-dir').value=p;save()}};$('choose-java').onclick=async()=>{const p=await window.merge.chooseFile();if(p){settings.javaPath=p;$('java-path').value=p;save()}};
$('min-ram').oninput=e=>{$('min-ram-val').textContent=`${e.target.value} GB`};$('max-ram').oninput=e=>{$('max-ram-val').textContent=`${e.target.value} GB`};
document.querySelectorAll('[data-color]').forEach(b=>b.onclick=()=>{settings.accent=b.dataset.color;applyTheme();document.querySelectorAll('[data-color]').forEach(x=>x.classList.toggle('selected',x===b));save();toast('Accent colour applied')});function applyTheme(){const accent=settings.accent||'#4ca8ff';document.documentElement.style.setProperty('--accent',accent);document.documentElement.style.setProperty('--accent-soft',`color-mix(in srgb,${accent} 22%,transparent)`);document.documentElement.style.setProperty('--accent-glow',`color-mix(in srgb,${accent} 42%,transparent)`);document.body.classList.toggle('theme-deep',settings.theme==='deep')}
$('save-settings').onclick=async()=>{settings.minRam=+$('min-ram').value;settings.maxRam=+$('max-ram').value;settings.width=+$('game-width').value;settings.height=+$('game-height').value;settings.theme=$('theme').value;settings.gameDir=$('game-dir').value;settings.javaPath=$('java-path').value;await save();applyTheme();$('ram-label').textContent=`${settings.maxRam} GB RAM`;toast('Settings saved')};
(async()=>{settings=await window.merge.getSettings();settings.accounts=settings.accounts||[{name:'Player',type:'offline'}];settings.mods=settings.mods||[];settings.packs=settings.packs||[];settings.friends=settings.friends||[];settings.activity=Array.isArray(settings.activity)?settings.activity.filter(item=>item&&item.sessionId&&item.startedAt):[];settings.modpacks=Array.isArray(settings.modpacks)?settings.modpacks:[];if($('pvp-launch-toggle')) $('pvp-launch-toggle').checked=settings.enablePvpMod!==false;const previousWallpaper=Number(settings.shaderWallpaperIndex);let nextWallpaper=Math.floor(Math.random()*shaderWallpapers.length);if(shaderWallpapers.length>1&&nextWallpaper===previousWallpaper)nextWallpaper=(nextWallpaper+1)%shaderWallpapers.length;settings.shaderWallpaperIndex=nextWallpaper;applyShaderWallpaper(nextWallpaper);refreshAccount();renderActivity();loadMinecraftVersions();updateVersion();renderInstalled();$('game-dir').value=settings.gameDir||'';$('java-path').value=settings.javaPath||'';$('min-ram').value=settings.minRam||2;$('max-ram').value=settings.maxRam||4;$('min-ram-val').textContent=`${$('min-ram').value} GB`;$('max-ram-val').textContent=`${$('max-ram').value} GB`;$('game-width').value=settings.width||1280;$('game-height').value=settings.height||720;$('theme').value=settings.theme||'midnight';$('ram-label').textContent=`${settings.maxRam||4} GB RAM`;document.querySelectorAll('[data-color]').forEach(x=>x.classList.toggle('selected',x.dataset.color===(settings.accent||'#4ca8ff')));applyTheme();loadPatchNotes();search('mod');search('resourcepack');await save()})();

$('save-profile-name')?.addEventListener('click',async()=>{
 const account=settings.accounts.find(item=>item.name===settings.selectedAccount);
 if(!account)return toast('Choose an account first.');
 if(account.type==='microsoft')return toast('Microsoft profile names are managed by Microsoft.');
 const name=$('profile-edit-name').value.trim();
 if(!/^[A-Za-z0-9_]{3,16}$/.test(name))return toast('Use a 3–16 character Minecraft username.');
 if(settings.accounts.some(item=>item!==account&&item.name.toLowerCase()===name.toLowerCase()))return toast('That profile name is already in your account list.');
 account.name=name;settings.selectedAccount=name;refreshAccount();await save();toast('Profile updated');
});
$('pvp-launch-toggle')?.addEventListener('change',async e=>{settings.enablePvpMod=e.target.checked;await save();toast(e.target.checked?'PvP mod enabled for future launches':'Stable vanilla launch enabled')});
$('install-pvp')?.addEventListener('click',async()=>{const b=$('install-pvp');b.disabled=true;b.textContent='Installing…';try{const result=await window.merge.installPvpMod();$('pvp-status').textContent=result.message;toast(result.message)}catch(e){$('pvp-status').textContent=e.message;toast(e.message)}finally{b.disabled=false;b.textContent='Install PvP mod'}});
$('open-pvp-folder')?.addEventListener('click',()=>window.merge.openPvpSource());
