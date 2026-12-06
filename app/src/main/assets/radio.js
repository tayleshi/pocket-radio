'use strict';

const el = id => document.getElementById(id);
const native = window.Radio;
const screens = ['listen', 'catalog', 'saved', 'add'];
const captions = {idle:'待播放',paused:'已暂停',playing:'直播中',buffering:'连接中',error:'连接失败',unavailable:'连接播放器'};
const namespace = 'http://www.w3.org/2000/svg';
const pageLength = 25;
const stations = restore('stations', []);
let favorites = restore('favorites', []);
let recent = restore('recent', []);
let selected = restore('selected', null);
let currentScreen = 'listen';
let previousScreen = 'listen';
let landscape = false;
let limit = pageLength;
let state = {status:'idle',station:null,remaining:0};
let requested = null;

function restore(key, fallback) {
  try { return JSON.parse(localStorage.getItem(key)) ?? fallback; }
  catch { return fallback; }
}

function save(key, value) {
  try { localStorage.setItem(key, JSON.stringify(value)); } catch { }
}

function icon(name) {
  const svg = document.createElementNS(namespace, 'svg');
  svg.classList.add('icon');
  svg.setAttribute('aria-hidden', 'true');
  const use = document.createElementNS(namespace, 'use');
  use.setAttribute('href', `#i-${name}`);
  svg.append(use);
  return svg;
}

function setIcon(id, name) { el(id).setAttribute('href', `#i-${name}`); }
function connectState(value) { return value === 'buffering' || value === 'playing'; }
function selectedStation() {
  return stations.find(row=>row.id===selected) || state.station || stations[0];
}

function choose(station) {
  selected = station.id;
  save('selected', selected);
  refreshPlayer();
}

function play(station) {
  if (!station) return;
  choose(station);
  if (!native || state.status === 'unavailable') return;
  if (state.station?.id === station.id && state.status === 'playing') return;
  requested = station;
  native.play(JSON.stringify(station));
  refreshPlayer();
}

function togglePlayer(station) {
  if (!station) return;
  if (station.id === (requested?.id || state.station?.id) && (requested || connectState(state.status))) {
    requested = null;
    native?.pause();
  } else play(station);
}

function tune(index, start) {
  if (!stations.length) return;
  const station = stations[(index + stations.length) % stations.length];
  choose(station);
  if (start && connectState(state.status)) play(station);
}

function redrawLists() {
  if (currentScreen === 'listen') renderFeatured();
  if (currentScreen === 'catalog') renderCatalog();
  if (currentScreen === 'saved') renderSaved();
}

function refreshPlayer() {
  const station = selectedStation();
  const stationStatus = station && requested?.id === station.id ? 'buffering'
    : station && station.id === state.station?.id ? state.status
    : state.status === 'unavailable' ? 'unavailable' : 'idle';
  const label = connectState(stationStatus) ? '暂停' : stationStatus === 'error' ? '重试' : '播放';
  const pictogram = connectState(stationStatus) ? 'pause' : stationStatus === 'error' ? 'retry' : 'play';
  el('station-title').textContent = station?.name || '请选择电台';
  el('station-meta').textContent = station ? meta(station) : '网络电台';
  el('state-label').textContent = captions[stationStatus] || captions.idle;
  el('player-error').hidden = stationStatus !== 'error';
  document.querySelector('.case').dataset.power = stationStatus;
  el('play-label').textContent = label;
  el('play').setAttribute('aria-label', label + (station?.name || '电台'));
  el('play').disabled = !station || !native || stationStatus === 'unavailable';
  setIcon('play-icon', pictogram);
  const dialIndex = stations.findIndex(row=>row.id===selected);
  el('dial').max = Math.max(0, stations.length-1);
  el('dial').value = Math.max(0, dialIndex);
  el('dial').setAttribute('aria-valuetext', station?.name || '');
  el('dial-position').textContent = dialIndex >= 0 ? `${dialIndex+1} / ${stations.length}` : '在线目录';
  el('dial').disabled = stations.length < 2;
  el('previous').disabled = stations.length < 2;
  el('next').disabled = stations.length < 2;
  const showMini = currentScreen !== 'listen' && !!state.station;
  el('mini').hidden = !showMini;
  if (showMini) {
    el('mini-title').textContent = state.station.name;
    el('mini-state').textContent = captions[state.status];
    el('mini-control').setAttribute('aria-label', connectState(state.status)?'暂停':'播放');
    setIcon('mini-icon', connectState(state.status)?'pause':state.status==='error'?'retry':'play');
  }
  const seconds = Math.ceil(state.remaining / 1000);
  const timer = seconds ? `${String(Math.floor(seconds/60)).padStart(2,'0')}:${String(seconds%60).padStart(2,'0')}` : '定时';
  el('timer-label').textContent = timer;
  el('timer').dataset.active = String(seconds > 0);
  el('timer-off').hidden = !seconds;
}

function meta(station) {
  return [station.region, station.genre].filter((value,index,parts)=>value&&parts.indexOf(value)===index).join(' · ');
}

function makeRow(station) {
  const row = document.createElement('div');
  row.className = 'station-row';
  row.dataset.current = String(state.station?.id === station.id);
  const main = document.createElement('button');
  main.type = 'button';
  main.className = 'station-main';
  main.setAttribute('aria-label', '播放' + station.name);
  const mark = document.createElement('span');
  mark.className = 'station-mark';
  mark.setAttribute('aria-hidden', 'true');
  mark.textContent = station.name.trim().slice(0,1).toUpperCase();
  const copy = document.createElement('span');
  const title = document.createElement('strong');
  title.textContent = station.name;
  const info = document.createElement('small');
  info.textContent = meta(station);
  copy.append(title, info);
  main.append(mark, copy);
  main.onclick = ()=>play(station);
  const favorite = document.createElement('button');
  favorite.type = 'button';
  favorite.className = 'station-favorite';
  function updateFavorite() {
    const active = favorites.some(row=>row.id===station.id);
    favorite.setAttribute('aria-pressed', String(active));
    favorite.setAttribute('aria-label', (active?'取消收藏':'收藏') + station.name);
  }
  favorite.append(icon('heart'));
  updateFavorite();
  favorite.onclick = ()=>{
    favorites = favorites.some(row=>row.id===station.id) ? favorites.filter(row=>row.id!==station.id) : [...favorites,station];
    save('favorites',favorites);
    updateFavorite();
    if (currentScreen === 'saved') renderSaved();
  };
  row.append(main,favorite);
  return row;
}

function renderRows(list, stations, empty) {
  const fragment = document.createDocumentFragment();
  if (!stations.length && empty) {
    const message = document.createElement('p');
    message.className = 'empty';
    message.textContent = empty;
    fragment.append(message);
  }
  for (const station of stations) fragment.append(makeRow(station));
  list.textContent = '';
  list.appendChild(fragment);
}

function renderFeatured() {
  el('featured-title').textContent = recent.length ? '最近收听' : '常听电台';
  renderRows(el('featured'), (recent.length ? recent : stations).slice(0,5), '点「添加电台」，粘贴你想听的地址。');
}

function renderCatalog() {
  const query = el('catalog-search').value.trim().toLowerCase();
  const rows = stations.filter(station=>station.name.toLowerCase().includes(query));
  el('station-count').textContent = `${rows.length} 个电台`;
  renderRows(el('stations'), rows.slice(0,limit), stations.length ? '没有找到匹配的电台。' : '这里会显示你添加的电台。');
  el('load-more').hidden = rows.length <= limit;
}

function renderSaved() {
  renderRows(el('saved'), favorites, '点电台旁边的心形按钮，常听的台就会显示在这里。');
  el('find-stations').hidden = favorites.length > 0;
}

function show(screen) {
  currentScreen = screen;
  for(const name of screens) el(`${name}-screen`).hidden = name !== screen;
  document.querySelectorAll('[data-screen]').forEach(button=>{
    if(button.dataset.screen === screen || button.dataset.screen === 'catalog' && screen === 'add') button.setAttribute('aria-current','page');
    else button.removeAttribute('aria-current');
  });
  el('main').scrollTop = 0;
  redrawLists();
  refreshPlayer();
}

function addStation(event) {
  event.preventDefault();
  const form = event.currentTarget;
  const input = form.elements.streamUrl;
  const message = el('station-message');
  const text = input.value.trim();
  let address;
  try { address = new URL(text); } catch { }
  if (!/^https:\/\//i.test(text) || !address?.hostname || address.username || address.password || address.href.length > 1000) {
    message.textContent = '请粘贴不带账号和密码的完整 HTTPS 音频地址。';
    message.hidden = false;
    input.setAttribute('aria-invalid', 'true');
    input.focus();
    return;
  }
  address.hash = '';
  let station = stations.find(item=>item.urls[0] === address.href);
  if (!station) {
    const name = form.elements.stationName.value.trim();
    const id = Array.from(crypto.getRandomValues(new Uint32Array(4)), value=>value.toString(16).padStart(8,'0')).join('');
    station = {id, name: name || address.hostname.slice(0,130), region:'自添电台', urls:[address.href]};
    stations.push(station);
    save('stations', stations);
  }
  form.reset();
  input.removeAttribute('aria-invalid');
  message.hidden = true;
  input.blur();
  show('listen');
  play(station);
}

window.setRadioState = value => {
  const previous = state.station?.id;
  state = value;
  if (requested && (requested.id === value.station?.id || value.status === 'unavailable')) requested = null;
  if (value.station && value.status === 'playing' && recent[0]?.id !== value.station.id) {
    recent = [value.station, ...recent.filter(item=>item.id!==value.station.id)].slice(0,20);
    save('recent',recent);
    redrawLists();
  } else if (previous !== value.station?.id) redrawLists();
  refreshPlayer();
};

window.setTheme = dark => document.documentElement.classList.toggle('dark',dark);
window.setRadioFocus = active => {
  if (active === landscape) return;
  landscape = active;
  document.documentElement.classList.toggle('landscape',active);
  el('focus-label').textContent = active ? '退出横屏' : '横屏';
  el('focus').setAttribute('aria-label',active ? '退出横屏专注模式' : '进入横屏专注模式');
  setIcon('focus-icon',active?'unfocus':'focus');
  if (active) { previousScreen = currentScreen; show('listen'); }
  else show(previousScreen);
};
window.radioBack = () => {
  if (el('timer-dialog').open) { el('timer-dialog').close(); return true; }
  if (currentScreen === 'add') { show('catalog'); return true; }
  if (currentScreen !== 'listen') { show('listen'); return true; }
  return false;
};

document.querySelectorAll('[data-screen]').forEach(button=>button.onclick=()=>{
  if (button.dataset.screen === 'catalog' && !stations.length) show('add');
  else show(button.dataset.screen);
});
el('view-all').onclick = ()=>show('add');
el('find-stations').onclick = ()=>show('add');
el('add-open').onclick = ()=>show('add');
el('directory-open').onclick = ()=>native?.openDirectory();
el('station-form').onsubmit = addStation;
el('catalog-search').oninput = ()=>{limit=pageLength;renderCatalog();};
el('load-more').onclick = ()=>{limit+=pageLength;renderCatalog();};
el('previous').onclick = ()=>tune(Math.max(0,stations.findIndex(row=>row.id===selected))-1,true);
el('next').onclick = ()=>tune(stations.findIndex(row=>row.id===selected)+1,true);
el('dial').oninput = event=>tune(Number(event.target.value),false);
el('dial').onchange = event=>tune(Number(event.target.value),true);
el('play').onclick = ()=>togglePlayer(selectedStation());
el('focus').onclick = ()=>native?.focus();
el('mini-control').onclick = ()=>togglePlayer(state.station);
el('mini-open').onclick = ()=>{if(state.station) choose(state.station);show('listen');};
el('timer').onclick = ()=>el('timer-dialog').showModal();
el('timer-cancel').onclick = ()=>el('timer-dialog').close();
function timer(minutes) { native?.timer(minutes); el('timer-dialog').close(); }
el('timer-off').onclick = ()=>timer(0);
document.querySelectorAll('[data-minutes]').forEach(button=>button.onclick=()=>timer(Number(button.dataset.minutes)));
el('timer-form').onsubmit = event=>{event.preventDefault();timer(Number(event.target.elements.minutes.value));};

if (!stations.some(row=>row.id===selected)) selected = stations[0]?.id ?? null;
show('listen');
native?.state();
