package com.dhruvi.upimesh.mesh;

import com.dhruvi.upimesh.crypto.HybridCryptoService;
import com.dhruvi.upimesh.dto.IngestResult;
import com.dhruvi.upimesh.dto.InjectRequest;
import com.dhruvi.upimesh.dto.MeshPacket;
import com.dhruvi.upimesh.dto.PaymentInstruction;
import com.dhruvi.upimesh.service.BridgeIngestionService;
import com.dhruvi.upimesh.service.IdempotencyService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Software stand-in for a Bluetooth mesh of phones.
 *
 * <ul>
 *   <li>inject: a phone with no signal creates an encrypted payment</li>
 *   <li>gossip: every phone shares what it holds with every other phone in range (ttl-1 per hop)</li>
 *   <li>flush: every phone that has internet uploads what it holds, all at the same time —
 *       this is exactly the situation the idempotency layer must survive</li>
 * </ul>
 */
@Service
public class MeshSimulatorService {

    private final HybridCryptoService crypto;
    private final BridgeIngestionService ingestion;
    private final IdempotencyService idempotency;
    private final int defaultTtl;
    private final Map<String, VirtualDevice> devices = new LinkedHashMap<>();

    public MeshSimulatorService(HybridCryptoService crypto, BridgeIngestionService ingestion,
                                IdempotencyService idempotency,
                                @Value("${upimesh.packet.default-ttl:5}") int defaultTtl) {
        this.crypto = crypto;
        this.ingestion = ingestion;
        this.idempotency = idempotency;
        this.defaultTtl = defaultTtl;
        createDefaultDevices();
    }

    private synchronized void createDefaultDevices() {
        devices.clear();
        devices.put("phone-alice", new VirtualDevice("phone-alice", false));
        devices.put("phone-bob", new VirtualDevice("phone-bob", false));
        devices.put("phone-carol", new VirtualDevice("phone-carol", false));
        devices.put("bridge-1", new VirtualDevice("bridge-1", true));
        devices.put("bridge-2", new VirtualDevice("bridge-2", true));
        devices.put("bridge-3", new VirtualDevice("bridge-3", true));
    }

    public synchronized Collection<VirtualDevice> devices() {
        return List.copyOf(devices.values());
    }

    public synchronized MeshPacket inject(InjectRequest req) {
        VirtualDevice device = require(req.deviceId());
        PaymentInstruction instruction = new PaymentInstruction(
                req.senderVpa(), req.receiverVpa(), req.amount(),
                UUID.randomUUID().toString(), System.currentTimeMillis());
        MeshPacket packet = new MeshPacket(UUID.randomUUID().toString(), defaultTtl, 0, crypto.encrypt(instruction));
        device.receive(packet);
        return packet;
    }

    /** One gossip round. Uses a snapshot so a packet moves at most one hop per round. */
    public synchronized int gossipRound() {
        Map<String, List<MeshPacket>> snapshot = new LinkedHashMap<>();
        devices.values().forEach(d -> snapshot.put(d.getId(), new ArrayList<>(d.packets())));

        int transfers = 0;
        for (var entry : snapshot.entrySet()) {
            for (MeshPacket p : entry.getValue()) {
                if (p.ttl() <= 0) {
                    continue;
                }
                MeshPacket forwarded = p.nextHop();
                for (VirtualDevice peer : devices.values()) {
                    if (!peer.getId().equals(entry.getKey()) && peer.receive(forwarded)) {
                        transfers++;
                    }
                }
            }
        }
        return transfers;
    }

    /** All online devices upload in parallel, to reproduce the real duplicate-upload race. */
    public List<IngestResult> flushBridges() throws Exception {
        List<VirtualDevice> bridges;
        synchronized (this) {
            bridges = devices.values().stream().filter(VirtualDevice::isOnline).toList();
        }
        List<IngestResult> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, bridges.size()))) {
            List<Future<List<IngestResult>>> futures = new ArrayList<>();
            for (VirtualDevice bridge : bridges) {
                futures.add(pool.submit(() -> bridge.drain().stream()
                        .map(p -> ingestion.ingest(p, bridge.getId()))
                        .toList()));
            }
            for (Future<List<IngestResult>> f : futures) {
                results.addAll(f.get());
            }
        }
        return results;
    }

    public synchronized VirtualDevice setOnline(String deviceId, boolean online) {
        VirtualDevice d = require(deviceId);
        d.setOnline(online);
        return d;
    }

    public synchronized void reset() {
        createDefaultDevices();
        idempotency.clear();
    }

    private VirtualDevice require(String id) {
        VirtualDevice d = devices.get(id);
        if (d == null) {
            throw new IllegalArgumentException("Unknown device: " + id);
        }
        return d;
    }
}
