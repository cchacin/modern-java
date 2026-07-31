module org.acme {
    requires java.net.http;
    requires java.sql;
    requires jdk.httpserver;
    requires jdk.incubator.vector;

    exports org.acme;
    exports org.acme.analysis;
    exports org.acme.model;
    exports org.acme.simulator;
    exports org.acme.storage;
    exports org.acme.web;
}
