/**
 * LiteraryNLP: local, cited evidence about English fiction for novelists. No network, no models,
 * no dependencies beyond the JDK.
 */
module org.dynamisengine.literarynlp {
    requires java.management;

    exports org.dynamisengine.literarynlp.analysis;
    exports org.dynamisengine.literarynlp.bench;
    exports org.dynamisengine.literarynlp.booknlp;
    exports org.dynamisengine.literarynlp.cast;
    exports org.dynamisengine.literarynlp.cli;
    exports org.dynamisengine.literarynlp.assessment;
    exports org.dynamisengine.literarynlp.contract;
    exports org.dynamisengine.literarynlp.editorial;
    exports org.dynamisengine.literarynlp.eval;
    exports org.dynamisengine.literarynlp.events;
    exports org.dynamisengine.literarynlp.interview;
    exports org.dynamisengine.literarynlp.journal;
    exports org.dynamisengine.literarynlp.json;
    exports org.dynamisengine.literarynlp.ontology;
    exports org.dynamisengine.literarynlp.provider;
    exports org.dynamisengine.literarynlp.reading;
    exports org.dynamisengine.literarynlp.revision;
    exports org.dynamisengine.literarynlp.run;
    exports org.dynamisengine.literarynlp.scope;
    exports org.dynamisengine.literarynlp.source;
    exports org.dynamisengine.literarynlp.span;
    exports org.dynamisengine.literarynlp.text;

    uses org.dynamisengine.literarynlp.provider.Provider;
}
