package com.example.sis.operator;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;

/** PostgreSQL18 catalog serialization v1 candidate. OIDs, owners, row data and sequence
 * current values are excluded. Definitions use a fixed search_path. No runtime enrollment.
 */
public final class DemoAdminMetadata {
    private DemoAdminMetadata() { }
    public static String canonical(JdbcClient jdbc) {
        String original=jdbc.sql("select current_setting('search_path')").query(String.class).single();
        try {return serialize(jdbc);}
        finally {jdbc.sql("select pg_catalog.set_config('search_path',:path,true)").param("path",original).query(String.class).single();}
    }
    private static String serialize(JdbcClient jdbc) {
        jdbc.sql("set local search_path = pg_catalog, public, sis_technical").update();
        var rows=new ArrayList<String>();
        rows.add("sis-pg18-metadata-v1");
        collect(jdbc,rows,"schema", "select jsonb_build_array(nspname)::text from pg_namespace where nspname !~ '^pg_' and nspname <> 'information_schema'");
        String scope=" n.nspname !~ '^pg_' and n.nspname <> 'information_schema' ";
        collect(jdbc,rows,"relation","select jsonb_build_array(n.nspname,c.relname,c.relkind,c.relpersistence,c.relrowsecurity,c.relforcerowsecurity)::text from pg_class c join pg_namespace n on n.oid=c.relnamespace where "+scope);
        collect(jdbc,rows,"column","""
                select jsonb_build_array(n.nspname,c.relname,a.attnum,a.attname,format_type(a.atttypid,a.atttypmod),
                a.attnotnull,a.attidentity,a.attgenerated,pg_get_expr(d.adbin,d.adrelid),cn.nspname,co.collname)::text
                from pg_attribute a join pg_class c on c.oid=a.attrelid join pg_namespace n on n.oid=c.relnamespace
                left join pg_attrdef d on d.adrelid=a.attrelid and d.adnum=a.attnum
                left join pg_collation co on co.oid=a.attcollation left join pg_namespace cn on cn.oid=co.collnamespace
                where a.attnum>0 and not a.attisdropped and
                """+scope);
        collect(jdbc,rows,"constraint","select jsonb_build_array(n.nspname,c.relname,k.conname,k.contype,k.convalidated,pg_get_constraintdef(k.oid,false))::text from pg_constraint k join pg_class c on c.oid=k.conrelid join pg_namespace n on n.oid=c.relnamespace where "+scope);
        collect(jdbc,rows,"index","select jsonb_build_array(n.nspname,c.relname,i.indisvalid,i.indisready,pg_get_indexdef(i.indexrelid,0,false))::text from pg_index i join pg_class c on c.oid=i.indrelid join pg_namespace n on n.oid=c.relnamespace where "+scope);
        collect(jdbc,rows,"sequence","select jsonb_build_array(n.nspname,c.relname,format_type(s.seqtypid,null),s.seqstart,s.seqincrement,s.seqmax,s.seqmin,s.seqcache,s.seqcycle)::text from pg_sequence s join pg_class c on c.oid=s.seqrelid join pg_namespace n on n.oid=c.relnamespace where "+scope);
        collect(jdbc,rows,"view","select jsonb_build_array(n.nspname,c.relname,pg_get_viewdef(c.oid,false))::text from pg_class c join pg_namespace n on n.oid=c.relnamespace where c.relkind in ('v','m') and "+scope);
        collect(jdbc,rows,"trigger","select jsonb_build_array(n.nspname,c.relname,t.tgname,t.tgenabled,pg_get_triggerdef(t.oid,false))::text from pg_trigger t join pg_class c on c.oid=t.tgrelid join pg_namespace n on n.oid=c.relnamespace where not t.tgisinternal and "+scope);
        collect(jdbc,rows,"routine","select jsonb_build_array(n.nspname,p.proname,pg_get_functiondef(p.oid))::text from pg_proc p join pg_namespace n on n.oid=p.pronamespace where p.prokind in ('f','p') and "+scope);
        collect(jdbc,rows,"enum","select jsonb_build_array(n.nspname,t.typname,e.enumsortorder,e.enumlabel)::text from pg_enum e join pg_type t on t.oid=e.enumtypid join pg_namespace n on n.oid=t.typnamespace where "+scope);
        return String.join("\n",rows)+"\n";
    }
    private static void collect(JdbcClient jdbc,List<String> rows,String kind,String sql) {
        var values=new ArrayList<>(jdbc.sql(sql).query(String.class).list());
        Collections.sort(values);for(String value:values)rows.add(kind+"\t"+value);
    }
    public static String sha256(String manifest) {
        try {return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(manifest.getBytes(StandardCharsets.UTF_8)));}
        catch(NoSuchAlgorithmException impossible) {throw new IllegalStateException(impossible);}
    }
}
