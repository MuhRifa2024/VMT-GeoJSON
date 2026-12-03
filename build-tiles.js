// Generate Vector Map Tiles (MVT .pbf), piramida XYZ: docs/tiles/{z}/{x}/{y}.pbf
// Setiap layer punya rentang zoom sendiri: dunia -> Indonesia -> Bandung
const fs = require('fs'), path = require('path');
const _g = require('geojson-vt'); const GeoJSONVT = _g.default || _g;
const vtpbf = require('vt-pbf');

const LAYERS = [
  { name: 'negara',   file: 'data/negara-dunia.geojson',           minz: 0,  maxz: 6  }, // seluruh dunia
  { name: 'provinsi', file: 'data/provinsi-indonesia.geojson',     minz: 3,  maxz: 8  }, // Indonesia
  { name: 'jalan',    file: 'data/jalan-radius-5km-lines.geojson', minz: 0,  maxz: 17 }, // Bandung
  { name: 'gedung',   file: 'data/714240044.geojson',              minz: 0,  maxz: 17 }, // kampus
];
const OUT = path.join(__dirname, 'docs', 'tiles');

const lon2x = (lon, z) => Math.min(2 ** z - 1, Math.max(0, Math.floor((lon + 180) / 360 * 2 ** z)));
const lat2y = (lat, z) => { const r = Math.max(-85.05, Math.min(85.05, lat)) * Math.PI / 180;
  return Math.min(2 ** z - 1, Math.max(0, Math.floor((1 - Math.log(Math.tan(r) + 1 / Math.cos(r)) / Math.PI) / 2 * 2 ** z))); };

let MINZ = 99, MAXZ = 0;
for (const L of LAYERS) {
  const gj = JSON.parse(fs.readFileSync(path.join(__dirname, L.file)));
  gj.features = gj.features.filter(f => f.geometry);
  let W = 180, S = 90, E = -180, N = -90;
  gj.features.forEach(f => (function w(c) { if (typeof c[0] === 'number') {
    W = Math.min(W, c[0]); E = Math.max(E, c[0]); S = Math.min(S, c[1]); N = Math.max(N, c[1]); } else c.forEach(w); })(f.geometry.coordinates));
  L.bbox = [W, S, E, N];
  L.idx = new GeoJSONVT(gj, { maxZoom: L.maxz, indexMaxZoom: L.maxz, tolerance: 3, extent: 4096, buffer: 64 });
  MINZ = Math.min(MINZ, L.minz); MAXZ = Math.max(MAXZ, L.maxz);
  console.log('loaded', L.name, gj.features.length, 'fitur, zoom', L.minz + '-' + L.maxz);
}

let count = 0, bytes = 0;
for (let z = MINZ; z <= MAXZ; z++) {
  const tiles = new Map(); // "x/y" -> {layerName: tile}
  for (const L of LAYERS) {
    if (z < L.minz || z > L.maxz) continue;
    const [W, S, E, N] = L.bbox;
    for (let x = lon2x(W, z); x <= lon2x(E, z); x++) for (let y = lat2y(N, z); y <= lat2y(S, z); y++) {
      const t = L.idx.getTile(z, x, y); if (!t) continue;
      const k = x + '/' + y; if (!tiles.has(k)) tiles.set(k, {}); tiles.get(k)[L.name] = t;
    }
  }
  for (const [k, layers] of tiles) {
    const [x, y] = k.split('/');
    const buf = vtpbf.fromGeojsonVt(layers, { version: 2 });
    fs.mkdirSync(path.join(OUT, String(z), x), { recursive: true });
    fs.writeFileSync(path.join(OUT, String(z), x, y + '.pbf'), buf);
    count++; bytes += buf.length;
  }
  console.log(`z${z}: ${tiles.size} tile`);
}
fs.writeFileSync(path.join(__dirname, 'docs', 'tilejson.json'), JSON.stringify({
  tilejson: '2.2.0', name: 'vmt-bandung', format: 'pbf', scheme: 'xyz', minzoom: MINZ, maxzoom: MAXZ,
  bounds: [-180, -85, 180, 85], center: [107.5762, -6.8735, 15],
  tiles: ['https://MuhRifa2024.github.io/vmt-bandung/tiles/{z}/{x}/{y}.pbf'],
  vector_layers: LAYERS.map(l => ({ id: l.name, minzoom: l.minz, maxzoom: l.maxz }))
}, null, 2));
console.log(`Total ${count} tile, ${(bytes / 1048576).toFixed(1)} MB`);
