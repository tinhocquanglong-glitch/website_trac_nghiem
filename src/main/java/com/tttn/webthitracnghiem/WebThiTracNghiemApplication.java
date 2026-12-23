package com.tttn.webthitracnghiem;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class WebThiTracNghiemApplication {

    public static void main(String[] args) {
        SpringApplication.run(WebThiTracNghiemApplication.class, args);
    }

}
