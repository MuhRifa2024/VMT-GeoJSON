# VMT Bandung (Vector Map Tile di GitHub Pages)

Struktur piramida tile (skema XYZ): `docs/tiles/{z}/{x}/{y}.pbf`  (zoom 0–17, format Mapbox Vector Tile)
Layer: `negara` (dunia, z0-6), `provinsi` (Indonesia, z3-8), `jalan` + `gedung` (Bandung, z0-17).

## Regenerasi tile
    npm install
    node build-tiles.js        # ubah MIN_Z / MAX_Z di dalam skrip bila perlu

## Pengujian curl (ganti USERNAME)
    BASE=https://USERNAME.github.io/vmt-bandung/tiles
    curl -I $BASE/0/0/0.pbf                 # z0, 1 tile
    curl -I $BASE/14/13089/8504.pbf         # z14
    curl -o t.pbf $BASE/17/104703/68044.pbf # z17 area gedung kampus
    curl -I $BASE/17/1/1.pbf                # 404 (di luar area data)
