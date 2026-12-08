package com.dhruvi.upimesh.web;

import com.dhruvi.upimesh.config.DataSeeder;
import com.dhruvi.upimesh.dto.IngestResult;
import com.dhruvi.upimesh.dto.InjectRequest;
import com.dhruvi.upimesh.dto.MeshPacket;
import com.dhruvi.upimesh.mesh.MeshSimulatorService;
import com.dhruvi.upimesh.mesh.VirtualDevice;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Demo-only endpoints that drive the simulated mesh. */
@RestController
@RequestMapping("/api/mesh")
public class MeshController {

    private final MeshSimulatorService mesh;
    private final DataSeeder seeder;

    public MeshController(MeshSimulatorService mesh, DataSeeder seeder) {
        this.mesh = mesh;
        this.seeder = seeder;
    }

    @GetMapping("/devices")
    public Collection<VirtualDevice> devices() {
        return mesh.devices();
    }

    @PostMapping("/inject")
    public MeshPacket inject(@Valid @RequestBody InjectRequest request) {
        return mesh.inject(request);
    }

    @PostMapping("/gossip")
    public Map<String, Integer> gossip() {
        return Map.of("transfers", mesh.gossipRound());
    }

    @PostMapping("/flush")
    public List<IngestResult> flush() throws Exception {
        return mesh.flushBridges();
    }

    @PostMapping("/devices/{id}/online")
    public VirtualDevice setOnline(@PathVariable String id, @RequestParam boolean value) {
        return mesh.setOnline(id, value);
    }

    @PostMapping("/reset")
    public Map<String, String> reset() {
        mesh.reset();
        seeder.reseed();
        return Map.of("status", "reset");
    }
}
