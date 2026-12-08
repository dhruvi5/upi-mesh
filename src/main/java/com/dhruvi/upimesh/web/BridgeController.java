package com.dhruvi.upimesh.web;

import com.dhruvi.upimesh.dto.IngestResult;
import com.dhruvi.upimesh.dto.MeshPacket;
import com.dhruvi.upimesh.service.BridgeIngestionService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The real upload endpoint a bridge phone would call once it has internet. */
@RestController
@RequestMapping("/api/bridge")
public class BridgeController {

    private final BridgeIngestionService ingestion;

    public BridgeController(BridgeIngestionService ingestion) {
        this.ingestion = ingestion;
    }

    @PostMapping("/ingest")
    public IngestResult ingest(@Valid @RequestBody MeshPacket packet,
                               @RequestHeader(value = "X-Bridge-Id", defaultValue = "unknown-bridge") String bridgeId) {
        return ingestion.ingest(packet, bridgeId);
    }
}
