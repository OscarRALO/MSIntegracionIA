package com.cobranza.debtor.repository;

import com.cobranza.debtor.model.Debtor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DebtorRepository extends JpaRepository<Debtor, Long> {

    Optional<Debtor> findByDocumentNumber(String documentNumber);

    Optional<Debtor> findByLinkCodeIgnoreCase(String linkCode);

    Optional<Debtor> findByTelegramChatId(String telegramChatId);

    List<Debtor> findByFullNameContainingIgnoreCaseOrDocumentNumberContainingIgnoreCase(String fullName, String documentNumber);
}
