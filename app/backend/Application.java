package app.backend;

import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.ClassPathBeanDefinitionScanner;
import org.springframework.context.annotation.FullyQualifiedAnnotationBeanNameGenerator;

// Features are not listed here: only enabled ones are scanned at startup.
// Beans are named by full class name, so two features may each have a class with the same name.
@SpringBootApplication(scanBasePackages = {"app", "core"}, nameGenerator = FullyQualifiedAnnotationBeanNameGenerator.class)
public class Application {

    public static void main(String[] args) throws Exception {
        if (java.util.List.of(args).contains("--migrate")) {
            Migrate.run();
            return;
        }
        SpringApplication application = new SpringApplication(Application.class);
        ApplicationContextInitializer<ConfigurableApplicationContext> features = context -> {
            String[] packages = Manifests.active().stream()
                    .filter(module -> !module.id().equals("core"))
                    .map(module -> module.javaPackage() + ".backend")
                    .toArray(String[]::new);
            if (packages.length > 0) {
                ClassPathBeanDefinitionScanner scanner = new ClassPathBeanDefinitionScanner((BeanDefinitionRegistry) context);
                scanner.setBeanNameGenerator(FullyQualifiedAnnotationBeanNameGenerator.INSTANCE);
                scanner.scan(packages);
            }
        };
        application.addInitializers(features);
        application.run(args);
    }
}
