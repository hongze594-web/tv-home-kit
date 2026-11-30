// The task package is built locally, including when the page is opened from disk.
'use strict';
const utf8 = new TextEncoder();
const crcTable = Uint32Array.from({length:256}, (_, index) => {
  let value = index;
  for (let bit = 0; bit < 8; bit++) value = (value >>> 1) ^ ((value & 1) ? 0xedb88320 : 0);
  return value >>> 0;
});
function crc32(data) {
  let value = 0xffffffff;
  for (const byte of data) value = (value >>> 8) ^ crcTable[(value ^ byte) & 255];
  return (value ^ 0xffffffff) >>> 0;
}
function zipHeader(size, signature) {
  const view = new DataView(new ArrayBuffer(size));
  view.setUint32(0, signature, true);
  return view;
}
// A small stored ZIP with UTF-8 names. All entry names originate in this application.
function taskArchive(files) {
  const body = [], directory = [];
  let offset = 0, directoryLength = 0;
  for (const [name, data] of Object.entries(files)) {
    const path = utf8.encode(name), crc = crc32(data);
    const local = zipHeader(30, 0x04034b50), central = zipHeader(46, 0x02014b50);
    local.setUint16(4, 20, true); central.setUint16(4, 20, true); central.setUint16(6, 20, true);
    for (const [header, shift] of [[local,0],[central,2]]) {
      header.setUint16(6+shift, 0x800, true);
      header.setUint16(12+shift, 33, true);
      header.setUint32(14+shift, crc, true);
      header.setUint32(18+shift, data.length, true);
      header.setUint32(22+shift, data.length, true);
      header.setUint16(26+shift, path.length, true);
    }
    central.setUint32(42, offset, true);
    body.push(local.buffer, path, data);
    directory.push(central.buffer, path);
    offset += 30 + path.length + data.length;
    directoryLength += 46 + path.length;
  }
  const end = zipHeader(22, 0x06054b50), count = Object.keys(files).length;
  end.setUint16(8,count,true); end.setUint16(10,count,true);
  end.setUint32(12,directoryLength,true); end.setUint32(16,offset,true);
  return new Blob([...body,...directory,end.buffer],{type:'application/zip'});
}
async function planLogo(source) {
  const image = new Image();
  image.src = source;
  await image.decode();
  const scale = Math.min(1, 1024/Math.max(image.naturalWidth,image.naturalHeight));
  const canvas = document.createElement('canvas');
  canvas.width = Math.max(1,Math.round(image.naturalWidth*scale));
  canvas.height = Math.max(1,Math.round(image.naturalHeight*scale));
  canvas.getContext('2d').drawImage(image,0,0,canvas.width,canvas.height);
  const png = await new Promise(resolve=>canvas.toBlob(resolve,'image/png'));
  if (!png) throw new Error('无法保存 Logo，请重新选择图片。');
  return new Uint8Array(await png.arrayBuffer());
}
async function downloadCompanyTask() {
  const button = byId('downloadPlan'), status = byId('planStatus');
  button.disabled = true;
  const revision = logoRevision, logo = logoUrl;
  const keys = {'投屏':'cast','HDMI':'hdmi','会议应用':'meeting'};
  const req = {schema:1, edition:'company', version:'0.2.0-company.1',
    title:byId('room').value.trim()||'我们的会议室', entries:entries().map(e=>keys[e]),
    logo:logo?'logo.png':null, model:byId('model').value.trim(), notes:byId('extra').value.trim()};
  try {
    const files = Object.fromEntries(Object.entries(companyFiles).map(([name,b64]) =>
      [name,Uint8Array.from(atob(b64),c=>c.charCodeAt(0))]));
    files['request.json'] = utf8.encode(JSON.stringify(req,null,2));
    if (logo) files['logo.png'] = await planLogo(logo);
    if (revision !== logoRevision) throw new Error('Logo 已更换，请重新下载。');
    const url = URL.createObjectURL(taskArchive(files));
    const a = document.createElement('a');
    a.href = url; a.download = 'TV-Home-Kit-会议室方案.zip';
    document.body.append(a); a.click(); a.remove();
    setTimeout(()=>URL.revokeObjectURL(url),30000);
    status.textContent = '下载已开始。解压后，用 WorkBuddy 打开能看到 request.json 的文件夹，发送下方这句话。';
  } catch (err) { status.textContent = '生成失败。'+err.message; }
  finally { button.disabled = false; }
}
