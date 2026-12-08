package com.dhruvi.upimesh.mesh;

import com.dhruvi.upimesh.dto.MeshPacket;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/** A simulated phone. It can hold packets and, if it has internet, act as a bridge. */
public class VirtualDevice {

    private final String id;
    private volatile boolean online;
    /** packetId -> packet. Keyed by ID so a device never stores the same packet twice. */
    private final ConcurrentHashMap<String, MeshPacket> held = new ConcurrentHashMap<>();

    public VirtualDevice(String id, boolean online) {
        this.id = id;
        this.online = online;
    }

    /** @return true if the packet was new to this device */
    public boolean receive(MeshPacket packet) {
        return held.putIfAbsent(packet.packetId(), packet) == null;
    }

    public Collection<MeshPacket> packets() {
        return List.copyOf(held.values());
    }

    public List<MeshPacket> drain() {
        List<MeshPacket> out = new ArrayList<>(held.values());
        held.clear();
        return out;
    }

    public void clear() {
        held.clear();
    }

    public String getId() { return id; }
    public boolean isOnline() { return online; }
    public void setOnline(boolean online) { this.online = online; }
    public int getPacketCount() { return held.size(); }
}
