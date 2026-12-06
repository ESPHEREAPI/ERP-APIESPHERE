package com.mcommerce.config_serveur;

import java.nio.file.*;
import java.util.*;
import org.eclipse.jgit.api.Git;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.context.properties.bind.*;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.*;
import org.springframework.core.io.*;
import org.springframework.cloud.config.server.environment.*;
import io.micrometer.observation.ObservationRegistry;
import static org.junit.jupiter.api.Assertions.*;

class AdminConfigurationIsolationTest {
    @TempDir Path temp;
    static final String ADMIN="esphere-ass-api/esphere-ass-administration-api/src/main/resources";
    static final String GATEWAY="esphere-ass-api/esphere-ass-gateway-proxy/src/main/resources";
    void write(Path root,String path,String content) throws Exception {
        Path p=root.resolve(path);Files.createDirectories(p.getParent());Files.writeString(p,content);
    }
    MultipleJGitEnvironmentRepository repository(boolean production) throws Exception {
        Path root=temp.resolve("repo");Files.createDirectories(root);
        write(root,ADMIN+"/application.yml","spring:\n  application:\n    name: esphere-ass-microservice-admin\n  profiles:\n    default: prod\nserver:\n  port: 8083\n");
        write(root,ADMIN+"/application-prod.yml","api:\n  external:\n    base-url: https://eattestation-api.asac.cm/api/v1\n");
        write(root,ADMIN+"/application-dev.yml","api:\n  external:\n    base-url: https://ppeatt-api.asac.cm/api/v1\n");
        write(root,GATEWAY+"/application.yml","spring:\n  profiles:\n    active: dev\nserver:\n  port: 4141\ngateway-only: true\n");
        write(root,GATEWAY+"/application-prod.yml","server:\n  port: 4141\n");
        try(var git=Git.init().setDirectory(root.toFile()).setInitialBranch("main").call()) {
            git.add().addFilepattern(".").call();git.commit().setMessage("isolated fixture").setAuthor("test","test@example.invalid").call();
        }
        var env=new StandardEnvironment();var loader=new YamlPropertySourceLoader();
        for(var source:loader.load("base",new ClassPathResource("application.yml")))env.getPropertySources().addLast(source);
        if(production)for(var source:loader.load("prod",new ClassPathResource("application-prod.yml")))env.getPropertySources().addFirst(source);
        env.getPropertySources().addFirst(new MapPropertySource("test",Map.of("GIT_CONFIG_URI",root.toUri().toString(),"GIT_CONFIG_BRANCH","main","GIT_USERNAME","","GIT_PASSWORD","","spring.cloud.config.server.git.clone-on-start",false)));
        var properties=Binder.get(env).bind("spring.cloud.config.server.git",Bindable.of(MultipleJGitEnvironmentProperties.class)).get();
        var repo=new MultipleJGitEnvironmentRepository(env,properties,ObservationRegistry.NOOP);repo.afterPropertiesSet();return repo;
    }
    Map<String,Object> flatten(org.springframework.cloud.config.environment.Environment result) {
        var merged=new LinkedHashMap<String,Object>();
        for(var source:result.getPropertySources())for(var entry:source.getSource().entrySet())merged.putIfAbsent(entry.getKey().toString(),entry.getValue());
        return merged;
    }
    @Test void productionServerReturnsOnlyAdminConfigForAdminAndKeepsItsPortAndAsacUrl() throws Exception {
        var repo=repository(true);var result=repo.findOne("esphere-ass-microservice-admin","prod","main");var values=flatten(result);
        assertFalse(result.getPropertySources().isEmpty());
        assertTrue(result.getPropertySources().stream().allMatch(source->source.getName().contains("esphere-ass-administration-api")));
        assertEquals(8083,values.get("server.port"));assertFalse(values.containsKey("gateway-only"));
        assertEquals("https://eattestation-api.asac.cm/api/v1",values.get("api.external.base-url"));
        assertFalse(values.containsKey("spring.profiles.active"));
    }
    @Test void developmentProfileKeepsThePpeUrlWithoutImportingGatewayActiveProfile() throws Exception {
        var repo=repository(false);var values=flatten(repo.findOne("esphere-ass-microservice-admin","dev","main"));
        assertEquals(8083,values.get("server.port"));assertEquals("https://ppeatt-api.asac.cm/api/v1",values.get("api.external.base-url"));
        assertFalse(values.containsKey("spring.profiles.active"));assertFalse(values.containsKey("gateway-only"));
    }
    @Test void gatewayContinuesUsingItsExistingRepositoryRouting() throws Exception {
        var repo=repository(true);var values=flatten(repo.findOne("esphere-ass-gateway-proxy","prod","main"));
        assertEquals(4141,values.get("server.port"));assertEquals(true,values.get("gateway-only"));
    }
    @Test void actualAdminBaseDeclaresADefaultInsteadOfForcingAnActiveProfile() throws Exception {
        Path path=Path.of("../esphere-ass-administration-api/src/main/resources/application.yml");
        var loader=new YamlPropertySourceLoader();var env=new StandardEnvironment();
        for(var source:loader.load("admin",new FileSystemResource(path)))env.getPropertySources().addLast(source);
        assertNull(env.getProperty("spring.profiles.active"));assertEquals("prod",env.getProperty("spring.profiles.default"));
    }
}
