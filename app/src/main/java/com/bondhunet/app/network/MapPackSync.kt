package com.bondhunet.app.network

import com.bondhunet.app.data.AppPreferences
import com.bondhunet.app.data.MapPack
import com.bondhunet.app.data.MapPackManager
import org.json.JSONObject
import java.io.File

/**
 * Offline map-pack distribution over the mesh (v1.2), built on the
 * generic [FileTransferService]: a map pack is one file transfer whose
 * manifest carries version metadata ({packId, version}) in `extra`.
 * The service owns chunking, retry, resume and SHA-256 verification;
 * this class owns only the map rules on top of it.
 *
 * HOW IT SPREADS: a phone that has a finished pack announces it
 * (FILE_ANNOUNCE, kind MAP_PACK) to every peer it connects to. A phone
 * that already has the SAME pack area but an OLDER version auto-fetches
 * the update in the background. A phone with NO pack does NOT
 * auto-download — it only gets one quiet card in the Settings map
 * section ("a nearby phone has a map") and downloads with one tap. A
 * phone that has a DIFFERENT area pack ignores the announce. This is
 * deliberate: a big file must never be forced onto a friend's phone.
 * Every phone that completes a pack announces it, so the pack spreads
 * hop-by-hop through the group — requests and chunks are relay
 * broadcasts, so transfer works across multiple hops, not just between
 * direct neighbours.
 *
 * NO-ANNOYANCE RULES (hard):
 * - The mesh is Wi-Fi Direct / hotspot only, so map transfer NEVER uses
 *   mobile data — by construction, not by a setting.
 * - Chunks are 64 KB, requested one at a time with a ~120 ms gap: slow,
 *   low-priority background traffic that never hogs the mesh.
 * - Progress is shown ONLY in the Settings map section. No notification
 *   is posted at all — not even one.
 * - One Settings toggle ([AppPreferences.meshMapSharingEnabled], default
 *   ON) stops ALL mesh map traffic — announce, fetch and serve — with
 *   one tap (enforced by the service's serveGate + the checks here).
 */
class MapPackSync(
    private val manager: MapPackManager,
    private val prefs: AppPreferences,
    private val fileTransfer: FileTransferService
) : FileTransferService.Listener {

    private fun sharingEnabled(): Boolean = prefs.meshMapSharingEnabled

    /** Manifest for the pack this phone currently has (if any). */
    fun currentPackManifest(): FileManifest? {
        val info = manager.currentPack() ?: return null
        return FileManifest(
            fileId = "mappack:${info.areaId}:${info.version}",
            name = "${info.areaId}${MapPack.PACK_EXTENSION}",
            sizeBytes = info.sizeBytes,
            sha256 = info.sha256,
            chunkCount = FileTransferService.chunkCountFor(info.sizeBytes),
            kind = FileTransferService.KIND_MAP_PACK,
            extra = JSONObject().apply {
                put("packId", info.areaId)
                put("version", info.version)
            }
        )
    }

    /** (Re-)register the current pack file with the transfer service. */
    fun refreshServing() {
        val manifest = currentPackManifest() ?: return
        val packId = manifest.extra?.optString("packId") ?: return
        fileTransfer.serveFile(manifest, manager.packFile(packId))
    }

    // ------------------------------------------------------------------
    // Announce.
    // ------------------------------------------------------------------

    /** Announce our finished pack to one peer (on connect) or to all. */
    fun announceTo(address: String?) {
        if (!sharingEnabled()) return
        val manifest = currentPackManifest() ?: return
        if (address != null) {
            fileTransfer.announceTo(manifest, address)
        } else {
            fileTransfer.announce(manifest)
        }
    }

    /** Announce to every connected peer (relayed). */
    fun announceAll() = announceTo(null)

    // ------------------------------------------------------------------
    // FileTransferService callbacks.
    // ------------------------------------------------------------------

    override fun onPeerConnected(address: String) {
        // Tell the new peer what map we have (if any).
        announceTo(address)
    }

    override fun onFileAnnounced(manifest: FileManifest, fromAddress: String) {
        if (manifest.kind != FileTransferService.KIND_MAP_PACK) return
        if (!sharingEnabled()) return
        val packId = manifest.extra?.optString("packId") ?: return
        val version = manifest.extra?.optString("version") ?: return
        val local = manager.currentPack()
        if (local != null && local.areaId == packId) {
            // Same area: auto-fetch ONLY when the peer has a newer version.
            if (version > local.version) {
                fileTransfer.startFetch(manifest, manager.packFile(packId))
            }
            return
        }
        if (local != null) {
            // We have a different area — never switch areas by itself.
            return
        }
        // No pack at all: do NOT auto-download. Show one quiet card in
        // the Settings map section; the user taps once to fetch it.
        manager.noteAvailableFromPeer(
            MapPackManager.AvailablePack(
                areaId = packId,
                version = version,
                sizeBytes = manifest.sizeBytes,
                fromAddress = fromAddress,
                manifest = manifest
            )
        )
    }

    override fun onFileProgress(fileId: String, received: Int, total: Int) {
        // fileId is "mappack:<areaId>:<version>" — parse it back.
        // (Media fileIds look different and are ignored here.)
        if (!fileId.startsWith("mappack:")) return
        val parts = fileId.removePrefix("mappack:").split(":")
        if (parts.size != 2) return
        manager.setMeshProgress(
            MapPackManager.MeshProgress(parts[0], parts[1], received, total, "")
        )
    }

    override fun onFileReceived(manifest: FileManifest, file: File) {
        if (manifest.kind != FileTransferService.KIND_MAP_PACK) return
        val packId = manifest.extra?.optString("packId") ?: return
        val version = manifest.extra?.optString("version") ?: return
        manager.installPackFile(packId, version, file, manifest.sha256)
        manager.setMeshProgress(null)
        manager.dismissAvailable()
        refreshServing()
        announceAll()
    }

    override fun onFileFailed(fileId: String, reason: String) {
        // A failed pack fetch just stops quietly — no popup, no retry
        // loop. The next announce will offer the pack again.
        manager.setMeshProgress(null)
    }

    /** User tapped "get it from a nearby phone" on the quiet notice. */
    fun startMeshFetch(available: MapPackManager.AvailablePack) {
        if (!sharingEnabled()) return
        fileTransfer.startFetch(available.manifest, manager.packFile(available.areaId))
    }
}
