package com.rally.media;

import com.rally.media.domain.MediaPurpose;
import com.rally.media.dto.UploadSignatureResponse;
import com.rally.media.service.CloudinaryConfigProperties;
import com.rally.media.service.MediaService;
import com.rally.membership.service.RallyAuthorizationService;
import com.rally.shared.exception.BadRequestException;
import com.rally.shared.exception.ForbiddenException;
import com.rally.shared.exception.ServiceUnavailableException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MediaServiceTest {

    @Mock
    private RallyAuthorizationService rallyAuthorizationService;

    private MediaService configuredService() {
        var config = new CloudinaryConfigProperties("demo-cloud", "demo-key", "demo-secret", 5_242_880);
        return new MediaService(config, rallyAuthorizationService);
    }

    @Test
    @DisplayName("WORKSPACE_FILE issues signed raw upload payload for active rally members")
    void workspaceFileSignsRawUploadForMember() {
        UUID userId = UUID.randomUUID();
        UUID rallyId = UUID.randomUUID();
        when(rallyAuthorizationService.isActiveMember(rallyId, userId)).thenReturn(true);

        UploadSignatureResponse sig = configuredService()
                .createSignedUpload(userId, MediaPurpose.WORKSPACE_FILE, rallyId);

        assertThat(sig.uploadUrl()).isEqualTo("https://api.cloudinary.com/v1_1/demo-cloud/raw/upload");
        assertThat(sig.folder()).isEqualTo("rally/resources/" + rallyId);
        assertThat(sig.allowedFormats()).isEmpty();
        assertThat(sig.useFilename()).isTrue();
        assertThat(sig.deliveryType()).isEqualTo("authenticated");
        assertThat(sig.signature()).hasSize(40);
    }

    @Test
    @DisplayName("WORKSPACE_RESOURCE issues signed image upload payload for active rally members")
    void workspaceResourceSignsImageUploadForMember() {
        UUID userId = UUID.randomUUID();
        UUID rallyId = UUID.randomUUID();
        when(rallyAuthorizationService.isActiveMember(rallyId, userId)).thenReturn(true);

        UploadSignatureResponse sig = configuredService()
                .createSignedUpload(userId, MediaPurpose.WORKSPACE_RESOURCE, rallyId);

        assertThat(sig.uploadUrl()).isEqualTo("https://api.cloudinary.com/v1_1/demo-cloud/image/upload");
        assertThat(sig.allowedFormats()).isEqualTo("jpg,jpeg,png,webp,gif");
        assertThat(sig.useFilename()).isFalse();
        assertThat(sig.deliveryType()).isEqualTo("authenticated");
    }

    @Test
    @DisplayName("Parses configured Cloudinary resource URLs and generates signed download-only payloads")
    void parsesConfiguredUrlAndFetchesPrivateBytes() {
        UUID rallyId = UUID.randomUUID();
        String legacyUrl = "https://res.cloudinary.com/demo-cloud/raw/upload/v1798033845/rally/resources/"
                + rallyId + "/ADI_ttoslp.pdf";
        var config = new CloudinaryConfigProperties("demo-cloud", "demo-key", "demo-secret", 5_242_880);
        byte[] samplePdf = "%PDF-1.7 sample".getBytes(StandardCharsets.UTF_8);

        MediaService okService = new MediaService(
                config,
                rallyAuthorizationService,
                signedUrl -> {
                    assertThat(signedUrl).startsWith("https://api.cloudinary.com/v1_1/demo-cloud/raw/download?");
                    assertThat(signedUrl).contains("attachment=true");
                    assertThat(signedUrl).contains("signature=");
                    return new MediaService.FetchedAsset(200, samplePdf, null);
                }
        );

        MediaService.CloudinaryAssetRef ref = okService.parseConfiguredCloudinaryUrl(legacyUrl);
        assertThat(ref).isNotNull();
        assertThat(ref.resourceType()).isEqualTo("raw");
        assertThat(ref.deliveryType()).isEqualTo("upload");
        assertThat(ref.filename()).isEqualTo("ADI_ttoslp.pdf");
        assertThat(okService.fetchPrivateResourceBytes(ref)).isEqualTo(samplePdf);
        assertThat(okService.buildPrivateDownloadUrl(ref.publicId(), "raw", "authenticated", null, Instant.now()))
                .contains("type=authenticated");

        MediaService restrictedService = new MediaService(
                config,
                rallyAuthorizationService,
                signedUrl -> new MediaService.FetchedAsset(401, new byte[0], "Deny delivery of PDF and ZIP")
        );
        assertThatThrownBy(() -> restrictedService.fetchPrivateResourceBytes(ref))
                .isInstanceOf(ServiceUnavailableException.class)
                .hasMessageContaining("Allow delivery of PDF and ZIP files");
    }

    @Test
    @DisplayName("WORKSPACE_FILE requires rallyId and active membership")
    void workspaceFileRejectsMissingRallyOrNonMember() {
        UUID userId = UUID.randomUUID();
        UUID rallyId = UUID.randomUUID();
        MediaService service = configuredService();

        assertThatThrownBy(() -> service.createSignedUpload(userId, MediaPurpose.WORKSPACE_FILE, null))
                .isInstanceOf(BadRequestException.class);

        when(rallyAuthorizationService.isActiveMember(rallyId, userId)).thenReturn(false);
        assertThatThrownBy(() -> service.createSignedUpload(userId, MediaPurpose.WORKSPACE_FILE, rallyId))
                .isInstanceOf(ForbiddenException.class);
    }
}
