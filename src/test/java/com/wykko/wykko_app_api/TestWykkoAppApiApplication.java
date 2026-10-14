package com.wykko.wykko_app_api;

import org.springframework.boot.SpringApplication;

public class TestWykkoAppApiApplication {

	public static void main(String[] args) {
		SpringApplication.from(WykkoAppApiApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
