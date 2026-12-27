package io.github.baobaoit.baofintech;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;

/** Entry point called by the external servlet container. There is no main method on purpose. */
@SpringBootApplication
public class BaoFintechApplication extends SpringBootServletInitializer {

    @Override
    protected SpringApplicationBuilder configure(SpringApplicationBuilder builder) {
        return builder.sources(BaoFintechApplication.class);
    }
}
