/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.internal.util.codec;

import io.github.suheng1921.keycrate.api.ConnectionFormat;
import io.github.suheng1921.keycrate.api.ConnectionSnapshot;
import io.github.suheng1921.keycrate.api.CredentialException;
import io.github.suheng1921.keycrate.api.FormatOptions;
import io.github.suheng1921.keycrate.internal.util.SecretBox;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Passphrase protected binary container.
 * <p>
 * Layout (all integers are big endian, the payload is a {@link JsonFormat} document sealed with
 * {@link SecretBox}): </p>
 * <pre>
 *  offset  size  field
 *  0       5     magic "DBCM1"
 *  5       1     container version (1)
 *  6       4     PBKDF2 iterations
 *  10      1     salt length (16)
 *  11      n     salt
 *  11+n    1     IV length (12)
 *  12+n    m     IV
 *  12+n+m  1     tag length (16)
 *  13+n+m  k     GCM authentication tag
 *  13+n+m+k 4    ciphertext length
 *  17+n+m+k  p   ciphertext
 * </pre>
 */
public final class DbcmFormat implements ConnectionFormat {

    /** Magic prefix of every container. */
    public static final String MAGIC = "DBCM1";
    /** Current container version. */
    public static final int VERSION = 1;

    private static final int MAGIC_LENGTH = MAGIC.length();

    private final JsonFormat delegate = new JsonFormat();

    @Override
    public String id() {
        return "dbcm";
    }

    @Override
    public String displayName() {
        return "KeyCrate encrypted package (.dbcm)";
    }

    @Override
    public String fileExtension() {
        return "dbcm";
    }

    @Override
    public boolean isEncrypted() {
        return true;
    }

    @Override
    public byte[] write(List<ConnectionSnapshot> connections, FormatOptions options) throws CredentialException {
        if (options == null || !options.hasPassphrase()) {
            throw new CredentialException("An encrypted export requires a passphrase");
        }
        byte[] payload = delegate.write(connections, options);
        SecretBox.Sealed sealed;
        try {
            sealed = SecretBox.seal(payload, options.passphrase(), SecretBox.DEFAULT_ITERATIONS);
        } finally {
            java.util.Arrays.fill(payload, (byte) 0);
        }
        ByteArrayOutputStream buffer = new ByteArrayOutputStream(64 + sealed.ciphertext().length);
        try (DataOutputStream out = new DataOutputStream(buffer)) {
            out.write(MAGIC.getBytes(StandardCharsets.US_ASCII));
            out.writeByte(VERSION);
            out.writeInt(sealed.iterations());
            writeBlock(out, sealed.salt());
            writeBlock(out, sealed.iv());
            writeBlock(out, sealed.tag());
            out.writeInt(sealed.ciphertext().length);
            out.write(sealed.ciphertext());
            out.flush();
        } catch (IOException e) {
            throw new CredentialException("Cannot build the encrypted container", e);
        }
        return buffer.toByteArray();
    }

    private static void writeBlock(DataOutputStream out, byte[] block) throws IOException {
        out.writeByte(block.length);
        out.write(block);
    }

    @Override
    public List<ConnectionSnapshot> read(byte[] content, FormatOptions options) throws CredentialException {
        if (options == null || !options.hasPassphrase()) {
            throw new CredentialException("An encrypted package requires a passphrase");
        }
        if (content == null || content.length < MAGIC_LENGTH + 1) {
            throw new CredentialException("The file is too short to be a KeyCrate package");
        }
        SecretBox.Sealed sealed;
        int cipherLength;
        byte[] ciphertext;
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(content))) {
            byte[] magic = new byte[MAGIC_LENGTH];
            in.readFully(magic);
            if (!MAGIC.equals(new String(magic, StandardCharsets.US_ASCII))) {
                throw new CredentialException("Not a KeyCrate package (bad magic)");
            }
            int version = in.readUnsignedByte();
            if (version != VERSION) {
                throw new CredentialException("Unsupported package version " + version);
            }
            int iterations = in.readInt();
            byte[] salt = readBlock(in);
            byte[] iv = readBlock(in);
            byte[] tag = readBlock(in);
            cipherLength = in.readInt();
            if (cipherLength < 0 || cipherLength > content.length) {
                throw new CredentialException("Corrupted package (bad payload length)");
            }
            ciphertext = new byte[cipherLength];
            in.readFully(ciphertext);
            sealed = new SecretBox.Sealed(iterations, salt, iv, ciphertext, tag);
        } catch (IOException e) {
            throw new CredentialException("Cannot read the KeyCrate package: " + e.getMessage(), e);
        }
        byte[] payload = SecretBox.open(sealed, options.passphrase());
        try {
            return delegate.read(payload, options);
        } finally {
            java.util.Arrays.fill(payload, (byte) 0);
        }
    }

    private static byte[] readBlock(DataInputStream in) throws IOException, CredentialException {
        int length = in.readUnsignedByte();
        if (length <= 0 || length > 64) {
            throw new CredentialException("Corrupted package (invalid block length " + length + ")");
        }
        byte[] block = new byte[length];
        in.readFully(block);
        return block;
    }
}
