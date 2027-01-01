package com.example.geoquiz.ui.map

import org.osmdroid.tileprovider.tilesource.XYTileSource

/**
 * Loads map tiles only from the phone's storage, never from the internet.
 *
 * Put tiles in `<osmdroid base path>/tiles/OfflineMapTiles/Z/X/Y.png`, where the base path is
 * `Android/data/com.example.geoquiz/files/osmdroid` on the phone's shared storage.
 */
class OfflineTileSource : XYTileSource(
    "OfflineMapTiles",
    0,
    18,
    256,
    ".png",
    emptyArray<String>(),
    "Offline Tiles - Map Data © OpenStreetMap contributors",
)
