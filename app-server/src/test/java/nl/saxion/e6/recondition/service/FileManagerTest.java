package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.ForbiddenException;
import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.entity.FileDescriptor;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.repository.FileDescriptorDao;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FileManagerTest {
  @Mock SecurityIdentity identity;
  @Mock FileDescriptorDao dao;
  @InjectMocks FileManager manager;
  @TempDir Path root;

  @BeforeEach
  void setup() throws Exception {
    Field field = FileManager.class.getDeclaredField("fileLibraryRoot");
    field.setAccessible(true);
    field.set(manager, root.toString());
  }

  private Organization organization(long id) {
    Organization org = new Organization();
    org.setId(id);
    return org;
  }

  @Test
  void createDerivesOwnerAndRejectsSpoofing() throws Exception {
    User user = new User();
    user.setId(1L);
    Organization org = organization(2);
    user.setOrganization(org);
    when(identity.getRealUser()).thenReturn(user);
    when(dao.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    FileDescriptor file = FileDescriptor.newFile("text/plain");
    assertSame(org, manager.create(file).getOwnedBy());
    assertTrue(Files.exists(root.resolve(file.getFilePath())));

    FileDescriptor spoofed = FileDescriptor.newFile("text/plain");
    spoofed.assignOwner(organization(3));
    assertThrows(IllegalStateException.class, () -> manager.create(spoofed));
    assertFalse(Files.exists(root.resolve(spoofed.getFilePath())));
  }

  @Test
  void rejectsMissingIdentityBeforeWriting() throws Exception {
    FileDescriptor file = FileDescriptor.newFile("text/plain");
    assertThrows(ForbiddenException.class, () -> manager.create(file));
    assertFalse(Files.exists(root.resolve(file.getFilePath())));
    verifyNoInteractions(dao);
  }

  @Test
  void updatesPreserveOriginalOwner() throws Exception {
    Organization org = organization(2);
    FileDescriptor stored = FileDescriptor.newFile("text/plain");
    stored.setId(1L);
    stored.assignOwner(org);
    Files.createDirectories(root.resolve(stored.getFilePath()).getParent());
    when(dao.find(1L)).thenReturn(Optional.of(stored));
    when(dao.merge(any())).thenAnswer(invocation -> invocation.getArgument(0));

    FileDescriptor update = FileDescriptor.newFile("text/plain");
    update.setId(1L);
    Files.createDirectories(root.resolve(update.getFilePath()).getParent());
    assertSame(org, manager.update(update).getOwnedBy());
    assertSame(org, manager.update(update, new ByteArrayInputStream(new byte[0])).getOwnedBy());
    update.assignOwner(organization(2));
    assertThrows(IllegalStateException.class, () -> update.assignOwner(organization(3)));
    FileDescriptor spoofed = FileDescriptor.newFile("text/plain");
    spoofed.setId(1L);
    spoofed.assignOwner(organization(3));
    assertThrows(IllegalStateException.class,
        () -> manager.update(spoofed, new ByteArrayInputStream(new byte[0])));
  }
}