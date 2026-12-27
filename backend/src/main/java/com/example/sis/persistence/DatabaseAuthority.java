package com.example.sis.persistence;

import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** F120-2 (#120, Arda 2026-12-27). Everything that can give the two logins authority is read from the PostgreSQL catalogs and compared
 * with the one approved list: role attributes, the whole membership graph, ownership, default privileges and every privilege of the four
 * SIS roles and of PUBLIC, and also whatever could switch the append-only audit or row access off. A fact that is missing or unexpected stops the start. Every login may read these catalogs, so no privilege is added.
 */
final class DatabaseAuthority {
    private static final String APPLICATION=DatabaseAccounts.APPLICATION,MIGRATOR=DatabaseAccounts.MIGRATOR,OWNER=DatabaseAccounts.SCHEMA_OWNER;
    private static final String RUNTIME=DatabaseAccounts.RUNTIME;
    private static final List<String> PRODUCT=List.of("student","department","course","academic_term","instructor","course_offering","enrollment","account","session","grade");

    /** True from scripts/sis_database_accounts.sql on, before the first migration. */
    static final Set<String> PREPARED=Set.of(
        "role "+APPLICATION+" t t f f f f f -1 -","role "+MIGRATOR+" t f f f f f f -1 -",
        "role "+RUNTIME+" f t f f f f f -1 -","role "+OWNER+" f t f f f f f -1 -",
        "member "+APPLICATION+" "+RUNTIME+" t t f","member "+MIGRATOR+" "+OWNER+" f t f",
        "reach "+APPLICATION+" "+RUNTIME,"reach "+MIGRATOR+" "+OWNER,
        "server-database postgres","server-database template0 closed","server-database template1",
        "database "+APPLICATION+" CONNECT","database "+MIGRATOR+" CONNECT","database "+OWNER+" CREATE",
        "schema pg_catalog PUBLIC USAGE","schema information_schema PUBLIC USAGE","schema public PUBLIC USAGE",
        "effective "+APPLICATION+" database CONNECT","effective "+MIGRATOR+" database CONNECT",
        "effective "+APPLICATION+" schema public USAGE","effective "+MIGRATOR+" schema public USAGE");
    /** Added by V1-V7. A later migration that grants anything has to change this list too. */
    static final Set<String> MIGRATED=migrated();
    /** May be there or not. The lease guard of scripts/require_migration_lease.sql (#65) is added later by a superuser; disabled or changed it is refused.
     * PostgreSQL grants PUBLIC the CONNECT on template0, which has no effect because template0 has to be closed.
     */
    private static final Set<String> OPTIONAL=Set.of("event-trigger sis_require_migration_lease O ddl_command_start public.require_migration_lease()",
        "database template0 PUBLIC CONNECT","effective "+APPLICATION+" database template0 CONNECT","effective "+MIGRATOR+" database template0 CONNECT");

    private static Set<String> migrated() {
        var facts=new TreeSet<>(Set.of("schema public "+RUNTIME+" USAGE","function public.reject_grade_audit_mutation() PUBLIC EXECUTE"));
        for(String table:PRODUCT)relation(facts,table,"DELETE","INSERT","SELECT","UPDATE");
        relation(facts,"grade_audit","INSERT","SELECT"); // append-only
        facts.add("trigger public.grade_audit grade_audit_append_only O rejecting CREATE TRIGGER grade_audit_append_only BEFORE DELETE OR UPDATE OR TRUNCATE"
            +" ON public.grade_audit FOR EACH STATEMENT EXECUTE FUNCTION public.reject_grade_audit_mutation()");
        return Set.copyOf(facts);
    }
    private static void relation(Set<String> facts,String table,String... privileges) {
        for(String privilege:privileges)granted(facts,table,privilege);
        for(String privilege:List.of("SELECT","USAGE"))granted(facts,table+"_id_seq",privilege);
    }
    private static void granted(Set<String> facts,String relation,String privilege) {
        facts.add("relation public."+relation+" "+RUNTIME+" "+privilege);
        facts.add("effective "+APPLICATION+" public."+relation+" "+privilege);
    }

    /** One row per fact. PUBLIC privileges on PostgreSQL's own objects count only when initdb did not grant them (pg_init_privs).
     * Objects from OID 16384 on were created after initdb, also inside pg_catalog.
     * "effective" is PostgreSQL's own answer for a login, over every path; the other rows show where a privilege comes from.
     * The server belongs to SIS alone: next to the current database it has "postgres", "template0" and "template1" and no other, also none that is closed for connections. A setting without
     * a role (ALTER DATABASE ... SET, ALTER ROLE ALL SET) reaches every login, so none is allowed; only its name is reported.
     */
    static final String FACTS="""
        with sis as (select oid,rolname::text as name from pg_roles where rolname in ('sis_app_runtime','sis_s404_migrator','sis_grade_runtime','sis_s404_schema_owner')),
        owner as (select oid from sis where name='sis_s404_schema_owner'),
        grantee as (select oid,name from sis union all select 0::oid,'PUBLIC'),
        here as (select oid,datdba,datacl from pg_database where datname=current_database()),
        space as (select oid,quote_ident(nspname) as name,nspowner,nspacl,nspname ~ '^pg_' or nspname='information_schema' as system from pg_namespace),
        granted as (
            select 'database' as object,a.*,h.datdba as holder from here h cross join lateral aclexplode(coalesce(h.datacl,acldefault('d',h.datdba))) a
            union all select 'database '||quote_ident(d.datname),a.*,d.datdba from here,pg_database d cross join lateral aclexplode(coalesce(d.datacl,acldefault('d',d.datdba))) a
                where d.oid<>here.oid
            union all select 'schema '||s.name,a.*,s.nspowner from space s cross join lateral aclexplode(coalesce(s.nspacl,acldefault('n',s.nspowner))) a
            union all select 'relation '||c.oid::regclass,a.*,c.relowner from pg_class c join space s on s.oid=c.relnamespace cross join lateral aclexplode(c.relacl) a
                where not (s.system and a.grantee=0)
            union all select 'column '||c.oid::regclass||'.'||quote_ident(t.attname),a.*,c.relowner from pg_attribute t join pg_class c on c.oid=t.attrelid join space s on s.oid=c.relnamespace
                cross join lateral aclexplode(t.attacl) a where not (s.system and a.grantee=0)
            union all select 'function '||p.oid::regprocedure||case when p.prosecdef then ' SECURITY DEFINER' else '' end,a.*,p.proowner from pg_proc p
                join space s on s.oid=p.pronamespace cross join lateral aclexplode(coalesce(p.proacl,acldefault('f',p.proowner))) a where not (s.system and p.oid<16384 and a.grantee=0)
            union all select 'parameter '||p.parname,a.*,null from pg_parameter_acl p cross join lateral aclexplode(p.paracl) a
            union all select 'tablespace '||quote_ident(t.spcname),a.*,t.spcowner from pg_tablespace t cross join lateral aclexplode(t.spcacl) a
            union all select 'foreign-data-wrapper '||quote_ident(w.fdwname),a.*,w.fdwowner from pg_foreign_data_wrapper w cross join lateral aclexplode(w.fdwacl) a
            union all select 'foreign-server '||quote_ident(f.srvname),a.*,f.srvowner from pg_foreign_server f cross join lateral aclexplode(f.srvacl) a
            union all select 'large-object '||l.oid,a.*,l.lomowner from pg_largeobject_metadata l cross join lateral aclexplode(l.lomacl) a),
        system_public as (
            select 'pg_proc'::regclass as class,p.oid,0 as part,'function '||p.oid::regprocedure as object,a.privilege_type from pg_proc p join space s on s.oid=p.pronamespace
                cross join lateral aclexplode(p.proacl) a where s.system and a.grantee=0
            union all select 'pg_class'::regclass,c.oid,0,'relation '||c.oid::regclass,a.privilege_type from pg_class c join space s on s.oid=c.relnamespace
                cross join lateral aclexplode(c.relacl) a where s.system and a.grantee=0 and not (s.name='information_schema' and a.privilege_type='SELECT')
            union all select 'pg_class'::regclass,c.oid,t.attnum,'column '||c.oid::regclass||'.'||quote_ident(t.attname),a.privilege_type from pg_attribute t join pg_class c on c.oid=t.attrelid
                join space s on s.oid=c.relnamespace cross join lateral aclexplode(t.attacl) a where s.system and a.grantee=0)
        select concat_ws(' ','role',r.rolname,r.rolcanlogin,r.rolinherit,r.rolsuper,r.rolcreatedb,r.rolcreaterole,r.rolreplication,r.rolbypassrls,r.rolconnlimit,case when r.rolconfig is null then '-' else 'configured' end)
            from pg_roles r where r.oid in (select oid from sis)
        union all select concat_ws(' ','setting',coalesce(sis.name,'every-role'),case s.setdatabase when 0 then 'every-database' else (select quote_ident(d.datname) from pg_database d where d.oid=s.setdatabase) end,split_part(c,'=',1))
            from here cross join pg_db_role_setting s cross join unnest(s.setconfig) c left join sis on sis.oid=s.setrole where sis.oid is not null or s.setrole=0 and s.setdatabase in (0,here.oid)
        union all select concat_ws(' ',case when d.datname in ('postgres','template0','template1') then 'server-database' else 'other-database' end,quote_ident(d.datname),
                case when d.datname='template0' then case when d.datallowconn then 'open' else 'closed' end end) from pg_database d,here where d.oid<>here.oid
        union all select concat_ws(' ','member',m.member::regrole,m.roleid::regrole,m.inherit_option,m.set_option,m.admin_option)
            from pg_auth_members m where m.member in (select oid from sis) or m.roleid in (select oid from sis)
        union all select concat_ws(' ','reach',sis.name,quote_ident(r.rolname)) from sis join pg_roles r on r.oid<>sis.oid where pg_has_role(sis.oid,r.oid,'MEMBER')
        union all select concat_ws(' ',g.object,to_.name,g.privilege_type,case when g.is_grantable then 'WITH GRANT OPTION' end)
            from granted g join grantee to_ on to_.oid=g.grantee where g.grantee is distinct from g.holder
        union all select concat_ws(' ','system',p.object,'PUBLIC',p.privilege_type) from system_public p
            left join pg_init_privs i on i.classoid=p.class and i.objoid=p.oid and i.objsubid=p.part
            where not exists (select from aclexplode(i.initprivs) b where b.grantee=0 and b.privilege_type=p.privilege_type)
        union all select concat_ws(' ','other-grant',sis.name,d.classid::regclass) from pg_shdepend d join sis on sis.oid=d.refobjid, here
            where d.refclassid='pg_authid'::regclass and d.deptype='a' and d.dbid in (0,here.oid) and d.classid not in ('pg_database'::regclass,'pg_namespace'::regclass,'pg_class'::regclass,
                'pg_proc'::regclass,'pg_parameter_acl'::regclass,'pg_tablespace'::regclass,'pg_foreign_data_wrapper'::regclass,'pg_foreign_server'::regclass,'pg_largeobject'::regclass)
        union all select concat_ws(' ','owns',sis.name,d.classid::regclass) from pg_shdepend d join sis on sis.oid=d.refobjid
            where d.refclassid='pg_authid'::regclass and d.deptype='o' and (sis.name<>'sis_s404_schema_owner' or d.dbid=0)
        union all select concat_ws(' ','foreign-owner schema',s.name,s.nspowner::regrole) from space s where not s.system and s.nspowner is distinct from (select oid from owner)
        union all select concat_ws(' ','foreign-owner relation',c.oid::regclass,c.relowner::regrole) from pg_class c join space s on s.oid=c.relnamespace
            where not s.system and c.relkind in ('r','p','v','m','S','f') and c.relowner is distinct from (select oid from owner)
        union all select concat_ws(' ','default-privileges',a.defaclrole::regrole,a.defaclnamespace,a.defaclobjtype) from pg_default_acl a
        union all select concat_ws(' ','trigger',c.oid::regclass,quote_ident(t.tgname),t.tgenabled,
                case when btrim(regexp_replace(p.prosrc,'\\s+',' ','g'))='BEGIN RAISE EXCEPTION ''Grade audit is append-only'' USING ERRCODE=''42501''; END;' then 'rejecting' else 'other-body' end,pg_get_triggerdef(t.oid))
            from pg_trigger t join pg_class c on c.oid=t.tgrelid join space s on s.oid=c.relnamespace join pg_proc p on p.oid=t.tgfoid where not s.system and not t.tgisinternal
        union all select concat_ws(' ','constraint-trigger',c.oid::regclass,t.tgenabled) from pg_trigger t join pg_class c on c.oid=t.tgrelid join space s on s.oid=c.relnamespace
            where not s.system and t.tgisinternal and t.tgenabled<>'O'
        union all select concat_ws(' ','event-trigger',quote_ident(e.evtname),e.evtenabled,e.evtevent,e.evtfoid::regprocedure,array_to_string(e.evttags,',')) from pg_event_trigger e
        union all select concat_ws(' ','row-security',c.oid::regclass,case when c.relrowsecurity then 'enabled' end,case when c.relforcerowsecurity then 'forced' end)
            from pg_class c join space s on s.oid=c.relnamespace where not s.system and (c.relrowsecurity or c.relforcerowsecurity)
        union all select concat_ws(' ','policy',p.polrelid::regclass,quote_ident(p.polname)) from pg_policy p
        union all select concat_ws(' ','effective',sis.name,e.object,e.privilege) from sis cross join lateral (
            select concat_ws(' ','database',case when d.oid<>here.oid then quote_ident(d.datname) end) as object,p as privilege from pg_database d,here,unnest(array['CONNECT','CREATE','TEMPORARY']) p
                where has_database_privilege(sis.oid,d.oid,p)
            union all select 'schema '||s.name,p from space s,unnest(array['CREATE','USAGE']) p where not s.system and has_schema_privilege(sis.oid,s.oid,p)
            union all select c.oid::regclass::text,p from pg_class c join space s on s.oid=c.relnamespace,unnest(array['SELECT','INSERT','UPDATE','DELETE','TRUNCATE','REFERENCES','TRIGGER','MAINTAIN']) p
                where not s.system and c.relkind in ('r','p','v','m','f') and has_table_privilege(sis.oid,c.oid,p)
            union all select c.oid::regclass::text,p from pg_class c join space s on s.oid=c.relnamespace,unnest(array['SELECT','UPDATE','USAGE']) p
                where not s.system and case when c.relkind='S' then has_sequence_privilege(sis.oid,c.oid,p) end) e
            where sis.name in ('sis_app_runtime','sis_s404_migrator')""";

    /** Before a migration the objects of V1-V7 may still be missing; afterwards the list has to match completely. */
    static void require(Statement session,boolean migrated) throws SQLException {
        var missing=new TreeSet<>(PREPARED);if(migrated)missing.addAll(MIGRATED);
        var unexpected=new TreeSet<String>();
        session.execute("set search_path=pg_catalog"); // no setting may redirect a name in this query
        try(var facts=session.executeQuery(FACTS)) {
            while(facts.next()) {
                String fact=String.valueOf(facts.getString(1));
                missing.remove(fact);
                if(!PREPARED.contains(fact)&&!MIGRATED.contains(fact)&&!OPTIONAL.contains(fact))unexpected.add(fact);
            }
        }
        session.execute("reset search_path");
        if(!missing.isEmpty()||!unexpected.isEmpty())throw new IllegalStateException(
            "The approved database authority is required. Unexpected: "+unexpected+", missing: "+missing);
    }
    private DatabaseAuthority() {}
}
