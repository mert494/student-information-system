package com.example.sis.health;
import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;import java.nio.file.attribute.FileTime;import java.time.Instant;
import org.junit.jupiter.api.*;import org.junit.jupiter.api.io.TempDir;
class HttpEvidenceInventoryTest {
 @TempDir Path temp;Path reports,inventory,xml;String token="2020-01-01T00:00:00Z";
 @BeforeEach void setup() throws Exception {reports=Files.createDirectory(temp.resolve("reports"));inventory=temp.resolve("inventory");Files.writeString(inventory,"inventory-version=1\nS.HttpIT\ta()\nS.HttpIT\tb()\n");Files.writeString(reports.resolve(".executed-build-token"),token);xml=reports.resolve("TEST-S.HttpIT.xml");write("S.HttpIT","a()","b()");}
 void write(String suite,String...cases)throws Exception{String s="<testsuite name='"+suite+"'>";for(String c:cases)s+="<testcase classname='"+suite+"' name='"+c+"'/>";Files.writeString(xml,s+"</testsuite>");}
 void check()throws Exception{HttpEvidenceInventory.verify(reports,inventory,token);}
 void fails(String message){assertTrue(assertThrows(IllegalArgumentException.class,this::check).getMessage().contains(message));}
 @Test void exactCurrentInventoryPasses()throws Exception{check();}
 @Test void droppedCaseFails()throws Exception{write("S.HttpIT","a()");fails("missing case");}
 @Test void foreignSuiteFails()throws Exception{write("Foreign.HttpIT","a()","b()");fails("unexpected suite");}
 @Test void duplicateCaseFails()throws Exception{write("S.HttpIT","a()","a()","b()");assertThrows(IllegalArgumentException.class,this::check);}
 @Test void unexpectedCaseFails()throws Exception{write("S.HttpIT","a()","b()","x()");assertThrows(IllegalArgumentException.class,this::check);}
 @Test void missingSuiteFails()throws Exception{Files.delete(xml);assertThrows(IllegalArgumentException.class,this::check);}
 @Test void duplicateSuiteFileFails()throws Exception{Files.copy(xml,reports.resolve("extra.xml"));assertThrows(IllegalArgumentException.class,this::check);}
 @Test void staleTokenFails()throws Exception{Files.writeString(reports.resolve(".executed-build-token"),"old");fails("stale execution token");}
 @Test void skippedExecutionWithoutMarkerFails()throws Exception{Files.delete(reports.resolve(".executed-build-token"));assertThrows(IllegalArgumentException.class,this::check);}
 @Test void staleReportEvenWithCurrentMarkerFails()throws Exception{Files.setLastModifiedTime(xml,FileTime.from(Instant.EPOCH));fails("stale report");}
 @Test void duplicateInventoryFails()throws Exception{Files.writeString(inventory,"inventory-version=1\nS.HttpIT\ta()\nS.HttpIT\ta()\n");assertThrows(IllegalArgumentException.class,this::check);}
 @Test void missingInventoryFails()throws Exception{Files.delete(inventory);assertThrows(Exception.class,this::check);}
 @Test void unsupportedInventoryVersionFails()throws Exception{Files.writeString(inventory,"inventory-version=2\nS.HttpIT\ta()\n");assertThrows(IllegalArgumentException.class,this::check);}
 @Test void renamedReportFails()throws Exception{Files.move(xml,reports.resolve("TEST-renamed.xml"));assertThrows(IllegalArgumentException.class,this::check);}
 @Test void foreignCaseClassFails()throws Exception{Files.writeString(xml,"<testsuite name='S.HttpIT'><testcase classname='Foreign' name='a()'/><testcase classname='S.HttpIT' name='b()'/></testsuite>");assertThrows(IllegalArgumentException.class,this::check);}
 @Test void malformedReportFails()throws Exception{Files.writeString(xml,"<testsuite");assertThrows(Exception.class,this::check);}
 @Test void unexpectedNestedSuiteFails()throws Exception{Files.writeString(xml,Files.readString(xml).replace("</testsuite>","<testsuite name='Foreign'/></testsuite>"));fails("nested suite");}
 @Test void nestedCaseFails()throws Exception{Files.writeString(xml,"<testsuite name='S.HttpIT'><wrapper><testcase classname='S.HttpIT' name='a()'/></wrapper><testcase classname='S.HttpIT' name='b()'/></testsuite>");fails("nested case");}
}
