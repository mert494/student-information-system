package com.example.sis.auth;
import static org.junit.jupiter.api.Assertions.*;
import com.example.sis.persistence.application.PostgresApplicationFixture;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.transaction.PlatformTransactionManager;
/** Fresh owned PostgreSQL database: actual advisory lock, Argon2id and commit, no mock store. */
class BootstrapPersistenceCheck {
 @Test void concurrentFirstAdminAndRepeatAttemptCannotCreateOrResetAnotherAdmin() throws Exception {
  try(var db=PostgresApplicationFixture.open("SIS_BOOTSTRAP_PERSISTENCE_URL","sis_bootstrap_")) {
   var hashing=new PasswordHashing();var store=new AccountSessionStore(db.jdbc());
   var bootstrap=new InitialAdminBootstrap(db.jdbc(),store,hashing,db.bean(PlatformTransactionManager.class));
   var gate=new CountDownLatch(1);var password=java.util.UUID.randomUUID().toString();
   try(var workers=Executors.newFixedThreadPool(2)) {
    Callable<Boolean> attempt=()->{gate.await();try {bootstrap.create("  FIRST-ADMIN  ",password);return true;}catch(InitialAdminBootstrap.AdminAlreadyExists exists){return false;}};
    var one=workers.submit(attempt);var two=workers.submit(attempt);gate.countDown();
    assertNotEquals(one.get(30,TimeUnit.SECONDS),two.get(30,TimeUnit.SECONDS));
   }
   assertEquals(1L,db.jdbc().sql("select count(*) from public.account").query(Long.class).single());
   String hash=db.jdbc().sql("select password_hash from public.account where role='ADMIN' and username_normalized='first-admin'").query(String.class).single();
   assertTrue(hashing.matches(password,hash));assertTrue(hash.startsWith("$argon2id$"));
   assertThrows(InitialAdminBootstrap.AdminAlreadyExists.class,()->bootstrap.create("replacement",password));
   assertEquals(hash,db.jdbc().sql("select password_hash from public.account").query(String.class).single());
   assertEquals(1L,db.jdbc().sql("select count(*) from public.account").query(Long.class).single());
  }
 }
}
