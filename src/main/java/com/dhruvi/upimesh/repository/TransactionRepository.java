package com.dhruvi.upimesh.repository;

import com.dhruvi.upimesh.model.Transaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    boolean existsByPacketHash(String packetHash);

    long countByPacketHash(String packetHash);

    List<Transaction> findAllByOrderByIdDesc();
}
