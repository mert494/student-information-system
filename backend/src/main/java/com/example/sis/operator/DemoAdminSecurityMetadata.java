package com.example.sis.operator;

import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Review candidate v2. Authority properties are names, never volatile OIDs or secrets.
 * Cluster role/membership/parameter grants deliberately affect this dedicated-server
 * signature. A shared cluster cannot silently masquerade as the isolated target.
 */
public final class DemoAdminSecurityMetadata {
    private DemoAdminSecurityMetadata() { }
    public static String canonical(JdbcClient jdbc) {
        String original=jdbc.sql("select current_setting('search_path')").query(String.class).single();
        try {
            jdbc.sql("set local search_path=pg_catalog,public,sis_technical").update();
            var rows=new ArrayList<String>();rows.add("sis-pg18-security-metadata-v2");rows.add(DemoAdminMetadata.canonical(jdbc).stripTrailing());
            collect(jdbc,rows,"schema-authority","select jsonb_build_array(n.nspname,pg_get_userbyid(n.nspowner))::text from pg_namespace n where n.nspname !~ '^pg_' and n.nspname<>'information_schema'");
            collect(jdbc,rows,"schema-acl","select jsonb_build_array(n.nspname,pg_get_userbyid(a.grantor),case when a.grantee=0 then 'PUBLIC' else pg_get_userbyid(a.grantee) end,a.privilege_type,a.is_grantable)::text from pg_namespace n cross join lateral aclexplode(coalesce(n.nspacl,acldefault('n',n.nspowner))) a where n.nspname !~ '^pg_' and n.nspname<>'information_schema'");
            String scope="n.nspname !~ '^pg_' and n.nspname<>'information_schema'";
            collect(jdbc,rows,"object-authority","select jsonb_build_array(n.nspname,c.relname,c.relkind,pg_get_userbyid(c.relowner),c.reloptions,c.relreplident,c.relrowsecurity,c.relforcerowsecurity)::text from pg_class c join pg_namespace n on n.oid=c.relnamespace where "+scope);
            collect(jdbc,rows,"object-acl","select jsonb_build_array(n.nspname,c.relname,pg_get_userbyid(a.grantor),case when a.grantee=0 then 'PUBLIC' else pg_get_userbyid(a.grantee) end,a.privilege_type,a.is_grantable)::text from pg_class c join pg_namespace n on n.oid=c.relnamespace cross join lateral aclexplode(coalesce(c.relacl,acldefault(case when c.relkind='S' then 'S'::\"char\" else 'r'::\"char\" end,c.relowner))) a where c.relkind in ('r','p','v','m','S','f') and "+scope);
            collect(jdbc,rows,"column-acl","select jsonb_build_array(n.nspname,c.relname,t.attname,pg_get_userbyid(a.grantor),case when a.grantee=0 then 'PUBLIC' else pg_get_userbyid(a.grantee) end,a.privilege_type,a.is_grantable)::text from pg_attribute t join pg_class c on c.oid=t.attrelid join pg_namespace n on n.oid=c.relnamespace cross join lateral aclexplode(t.attacl) a where t.attnum>0 and not t.attisdropped and "+scope);
            collect(jdbc,rows,"routine-acl","select jsonb_build_array(n.nspname,p.proname,pg_get_function_identity_arguments(p.oid),pg_get_userbyid(p.proowner),pg_get_userbyid(a.grantor),case when a.grantee=0 then 'PUBLIC' else pg_get_userbyid(a.grantee) end,a.privilege_type,a.is_grantable)::text from pg_proc p join pg_namespace n on n.oid=p.pronamespace cross join lateral aclexplode(coalesce(p.proacl,acldefault('f',p.proowner))) a where ("+scope+") or (n.nspname='pg_catalog' and p.proname='pg_control_system')");
            collect(jdbc,rows,"type-acl","select jsonb_build_array(n.nspname,t.typname,pg_get_userbyid(t.typowner),pg_get_userbyid(a.grantor),case when a.grantee=0 then 'PUBLIC' else pg_get_userbyid(a.grantee) end,a.privilege_type,a.is_grantable)::text from pg_type t join pg_namespace n on n.oid=t.typnamespace cross join lateral aclexplode(coalesce(t.typacl,acldefault('T',t.typowner))) a where "+scope);
            collect(jdbc,rows,"default-acl","select jsonb_build_array(pg_get_userbyid(d.defaclrole),coalesce(n.nspname,'*'),d.defaclobjtype,pg_get_userbyid(a.grantor),case when a.grantee=0 then 'PUBLIC' else pg_get_userbyid(a.grantee) end,a.privilege_type,a.is_grantable)::text from pg_default_acl d left join pg_namespace n on n.oid=d.defaclnamespace cross join lateral aclexplode(d.defaclacl) a");
            collect(jdbc,rows,"database-authority","select jsonb_build_array(pg_get_userbyid(d.datdba),d.datallowconn,d.datconnlimit,d.datistemplate,pg_get_userbyid(a.grantor),case when a.grantee=0 then 'PUBLIC' else pg_get_userbyid(a.grantee) end,a.privilege_type,a.is_grantable)::text from pg_database d cross join lateral aclexplode(coalesce(d.datacl,acldefault('d',d.datdba))) a where d.datname=current_database()");
            collect(jdbc,rows,"role","select jsonb_build_array(rolname,rolsuper,rolinherit,rolcreaterole,rolcreatedb,rolcanlogin,rolreplication,rolbypassrls,rolconnlimit,rolvaliduntil,rolconfig)::text from pg_roles");
            collect(jdbc,rows,"membership","select jsonb_build_array(pg_get_userbyid(roleid),pg_get_userbyid(member),pg_get_userbyid(grantor),admin_option,inherit_option,set_option)::text from pg_auth_members");
            collect(jdbc,rows,"role-setting","select jsonb_build_array(case when s.setdatabase=0 then '*' else d.datname end,case when s.setrole=0 then '*' else pg_get_userbyid(s.setrole) end,s.setconfig)::text from pg_db_role_setting s left join pg_database d on d.oid=s.setdatabase where s.setdatabase=0 or d.datname=current_database()");
            collect(jdbc,rows,"rls-policy","select jsonb_build_array(schemaname,tablename,policyname,permissive,array(select unnest(roles) order by 1),cmd,qual,with_check)::text from pg_policies where schemaname !~ '^pg_' and schemaname<>'information_schema'");
            collect(jdbc,rows,"extension","select jsonb_build_array(e.extname,e.extversion,n.nspname,pg_get_userbyid(e.extowner),e.extrelocatable,array(select v::regclass::text from unnest(e.extconfig) v order by 1),e.extcondition)::text from pg_extension e join pg_namespace n on n.oid=e.extnamespace");
            collect(jdbc,rows,"parameter-acl","select jsonb_build_array(p.parname,pg_get_userbyid(a.grantor),case when a.grantee=0 then 'PUBLIC' else pg_get_userbyid(a.grantee) end,a.privilege_type,a.is_grantable)::text from pg_parameter_acl p cross join lateral aclexplode(p.paracl) a");
            collect(jdbc,rows,"event-trigger","select jsonb_build_array(evtname,evtevent,pg_get_userbyid(evtowner),evtfoid::regprocedure::text,evtenabled,evttags)::text from pg_event_trigger");
            if(jdbc.sql("select exists(select 1 from pg_foreign_server) or exists(select 1 from pg_foreign_table)").query(Boolean.class).single())throw new IllegalArgumentException("Foreign authority is outside this contract");
            return String.join("\n",rows)+"\n";
        } finally {jdbc.sql("select pg_catalog.set_config('search_path',:path,true)").param("path",original).query(String.class).single();}
    }
    private static void collect(JdbcClient jdbc,List<String> rows,String kind,String sql) {
        var values=new ArrayList<>(jdbc.sql(sql).query(String.class).list());Collections.sort(values);for(String value:values)rows.add(kind+"\t"+value);
    }
}
