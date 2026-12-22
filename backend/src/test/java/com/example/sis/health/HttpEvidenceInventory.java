package com.example.sis.health;

import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;

/** #53 local D-H2 candidate. Inventory authority/review ownership remains PENDING. */
final class HttpEvidenceInventory {
    static void verify(Path reports,Path inventory,String token) throws Exception {
        if(token==null||token.isBlank())throw new IllegalArgumentException("HTTP inventory FAILED: missing build token");
        Instant start=Instant.parse(token);
        Map<String,Set<String>> expected=new LinkedHashMap<>();
        var lines=Files.readAllLines(inventory,StandardCharsets.UTF_8);
        if(lines.isEmpty()||!lines.get(0).equals("inventory-version=1"))throw new IllegalArgumentException("HTTP inventory FAILED: unsupported version");
        for(String line:lines.subList(1,lines.size())) {
            if(line.isBlank()||line.startsWith("#"))continue;
            String[] fields=line.split("\\t",-1);
            if(fields.length!=2||fields[0].isBlank()||fields[1].isBlank()||!expected.computeIfAbsent(fields[0],x->new LinkedHashSet<>()).add(fields[1]))throw new IllegalArgumentException("HTTP inventory FAILED: duplicate or malformed inventory case");
        }
        if(expected.isEmpty())throw new IllegalArgumentException("HTTP inventory FAILED: empty inventory");
        Path marker=reports.resolve(".executed-build-token");
        if(!Files.isRegularFile(marker,LinkOption.NOFOLLOW_LINKS)||!Files.readString(marker).equals(token))throw new IllegalArgumentException("HTTP inventory FAILED: missing or stale execution token");
        Set<String> observedSuites=new HashSet<>();
        try(var paths=Files.list(reports)) {
            for(Path path:paths.filter(p->p.getFileName().toString().endsWith(".xml")).toList()) {
                if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)||Files.getLastModifiedTime(path).toInstant().isBefore(start))throw new IllegalArgumentException("HTTP inventory FAILED: stale report");
                var f=DocumentBuilderFactory.newInstance();f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING,true);f.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD,"");f.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");f.setXIncludeAware(false);f.setExpandEntityReferences(false);
                Element suite;try(var in=Files.newInputStream(path)){suite=f.newDocumentBuilder().parse(in).getDocumentElement();}
                String name=suite.getAttribute("name");
                if(suite.getElementsByTagName("testsuite").getLength()!=0)throw new IllegalArgumentException("HTTP inventory FAILED: nested suite");
                if(!suite.getTagName().equals("testsuite")||!expected.containsKey(name)||!observedSuites.add(name)||!path.getFileName().toString().equals("TEST-"+name+".xml"))throw new IllegalArgumentException("HTTP inventory FAILED: foreign, duplicate or unexpected suite");
                Set<String> actual=new HashSet<>();var cases=suite.getElementsByTagName("testcase");
                for(int i=0;i<cases.getLength();i++) {
                    Element c=(Element)cases.item(i);String test=c.getAttribute("name");
                    if(c.getParentNode()!=suite)throw new IllegalArgumentException("HTTP inventory FAILED: nested case");
                    if(!c.getAttribute("classname").equals(name)||!expected.get(name).contains(test)||!actual.add(test))throw new IllegalArgumentException("HTTP inventory FAILED: foreign, duplicate or unexpected case");
                }
                if(!actual.equals(expected.get(name)))throw new IllegalArgumentException("HTTP inventory FAILED: missing case");
            }
        }
        if(!observedSuites.equals(expected.keySet()))throw new IllegalArgumentException("HTTP inventory FAILED: missing suite");
    }
}
