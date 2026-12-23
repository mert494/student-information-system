package com.example.sis.operator;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.util.*;

/** Reserve before DB access, publish only after commit. No overwrite or credential fields.
 * Parent directory must already exist and be operator-owned. POSIX/Windows initial private
 * file attributes avoid a create-then-chmod exposure window. No receipt on unsupported FS.
 */
final class DemoAdminReceipt implements AutoCloseable {
    private final Path path;
    private final Path anchor;
    private final FileChannel channel;
    private boolean published;
    private DemoAdminReceipt(Path path,FileChannel channel,Path anchor) {
        this.path=path;this.channel=channel;
        this.anchor=anchor;
    }
    static DemoAdminReceipt reserve(Path requested) throws IOException {
        Path path=requested.toAbsolutePath().normalize();Path parent=path.getParent();
        if(parent==null)throw new IOException("Private real output directory required");
        for(Path part=parent;part!=null;part=part.getParent()) {
            var attrs=Files.readAttributes(part,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
            if(attrs.isSymbolicLink() || attrs.isOther())throw new IOException("Output directory aliases forbidden");
        }
        parent=parent.toRealPath();path=parent.resolve(path.getFileName());
        if(Files.exists(path,LinkOption.NOFOLLOW_LINKS))throw new FileAlreadyExistsException("Output already exists");
        var operator=parent.getFileSystem().getUserPrincipalLookupService().lookupPrincipalByName(System.getProperty("user.name"));
        if(!operator.equals(Files.getOwner(parent)))throw new IOException("Operator-owned output directory required");
        FileAttribute<?> attribute;
        if(Files.getFileStore(parent).supportsFileAttributeView("posix"))
            attribute=PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"));
        else if(Files.getFileStore(parent).supportsFileAttributeView("acl")) {
            UserPrincipal owner=Files.getOwner(parent);
            var entry=AclEntry.newBuilder().setType(AclEntryType.ALLOW).setPrincipal(owner)
                    .setPermissions(EnumSet.allOf(AclEntryPermission.class)).build();
            attribute=new FileAttribute<List<AclEntry>>() {
                public String name(){return "acl:acl";}
                public List<AclEntry> value(){return List.of(entry);}
            };
        } else throw new IOException("Private file creation unsupported");
        var options=Set.<OpenOption>of(StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS);
        var channel=FileChannel.open(path,options,attribute);
        Path anchor=parent.resolve(".sis-demo-admin-"+UUID.randomUUID()+".reserved");
        try {Files.createLink(anchor,path);return new DemoAdminReceipt(path,channel,anchor);}
        catch(IOException failure) {channel.close();throw failure;}
    }
    void publish(String mode,String environment,long accountId) throws IOException {
        if(published || !Set.of("CREATE_NEW_ONLY","VERIFY_ONLY").contains(mode)
                || !Set.of("demo","test").contains(environment) || accountId<1)throw new IOException("Invalid receipt");
        requireReservedFile();
        String json="{\"schemaVersion\":1,\"mode\":\""+mode+"\",\"status\":\"SUCCESS\",\"accountId\":"+accountId
                +",\"role\":\"ADMIN\",\"environment\":\""+environment+"\"}\n";
        var buffer=ByteBuffer.wrap(json.getBytes(StandardCharsets.UTF_8));
        try {while(buffer.hasRemaining())channel.write(buffer);channel.force(true);requireReservedFile();published=true;}
        catch(IOException failure) {channel.truncate(0);channel.force(true);throw failure;}
    }
    private void requireReservedFile() throws IOException {
        var attributes=Files.readAttributes(path,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
        if(!attributes.isRegularFile() || !Files.isSameFile(path,anchor))throw new IOException("Reserved output replaced");
    }
    @Override public void close() throws IOException {
        channel.close();
        try {
            if(!published && Files.exists(path,LinkOption.NOFOLLOW_LINKS) && !Files.isSymbolicLink(path) && Files.isSameFile(path,anchor))Files.delete(path);
        } finally {Files.deleteIfExists(anchor);}
    }
}
