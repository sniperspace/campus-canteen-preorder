package com.campus.canteen;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.web.server.servlet.context.ServletComponentScan;

@SpringBootApplication
@ServletComponentScan   // picks up @WebServlet classes such as MenuSearchServlet
public class CanteenPreorderApplication {

	public static void main(String[] args) {
		SpringApplication.run(CanteenPreorderApplication.class, args);
	}

}
