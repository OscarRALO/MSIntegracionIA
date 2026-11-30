package com.cobranza.debtor;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class DebtorServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(DebtorServiceApplication.class, args);
    }
}
