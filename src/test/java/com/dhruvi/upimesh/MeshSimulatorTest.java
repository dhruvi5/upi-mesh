package com.dhruvi.upimesh;

import com.dhruvi.upimesh.config.DataSeeder;
import com.dhruvi.upimesh.dto.IngestResult;
import com.dhruvi.upimesh.dto.IngestResult.Outcome;
import com.dhruvi.upimesh.dto.InjectRequest;
import com.dhruvi.upimesh.mesh.MeshSimulatorService;
import com.dhruvi.upimesh.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class MeshSimulatorTest {

    @Autowired MeshSimulatorService mesh;
    @Autowired DataSeeder seeder;
    @Autowired TransactionRepository transactions;

    @BeforeEach
    void reset() {
        mesh.reset();
        seeder.reseed();
    }

    @Test
    void paymentGossipedToThreeBridgesSettlesOnce() throws Exception {
        mesh.inject(new InjectRequest("phone-alice", "alice@upi", "bob@upi", new BigDecimal("250.00")));
        mesh.gossipRound();

        List<IngestResult> results = mesh.flushBridges();

        assertThat(results).hasSize(3);   // three online bridges each uploaded a copy
        assertThat(results).filteredOn(r -> r.outcome() == Outcome.SETTLED).hasSize(1);
        assertThat(results).filteredOn(r -> r.outcome() == Outcome.DUPLICATE).hasSize(2);
        assertThat(transactions.count()).isEqualTo(1);
        assertThat(transactions.findAll().get(0).getHopCount()).isEqualTo(1);
    }
}
