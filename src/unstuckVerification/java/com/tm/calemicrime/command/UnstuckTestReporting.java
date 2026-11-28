package com.tm.calemicrime.command;

import java.nio.file.*;
import java.util.*;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.*;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import net.minecraft.gametest.framework.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

@EventBusSubscriber(modid="calemicrime")
public final class UnstuckTestReporting implements TestReporter {
    private final Map<String,GameTestInfo> results=new TreeMap<>();
    private final TestReporter log=new LogTestReporter();
    @SubscribeEvent public static void start(ServerStartedEvent event) {GlobalTestReporter.replaceWith(new UnstuckTestReporting());}
    @Override public void onTestFailed(GameTestInfo info) {log.onTestFailed(info);results.put(info.getTestName(),info);}
    @Override public void onTestSuccess(GameTestInfo info) {log.onTestSuccess(info);results.put(info.getTestName(),info);}
    @Override public void finish() {
        try {
            var doc=DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument();var suite=doc.createElement("testsuite");doc.appendChild(suite);
            suite.setAttribute("tests",Integer.toString(results.size()));suite.setAttribute("failures",Long.toString(results.values().stream().filter(t->t.getError()!=null).count()));
            for(var info:results.values()) {var test=doc.createElement("testcase");test.setAttribute("name",info.getTestName());suite.appendChild(test);
                if(info.getError()!=null) {var failure=doc.createElement("failure");failure.setAttribute("message",info.getError().toString());test.appendChild(failure);}}
            Path path=Path.of("test-results/gametest.xml");Files.createDirectories(path.getParent());
            TransformerFactory.newInstance().newTransformer().transform(new DOMSource(doc),new StreamResult(path.toFile()));
        } catch(Exception failure) {throw new IllegalStateException(failure);}
    }
}

