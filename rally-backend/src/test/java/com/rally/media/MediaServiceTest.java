package com.rally.media;

import com.rally.media.domain.MediaPurpose;
import com.rally.media.dto.UploadSignatureResponse;
import com.rally.media.service.CloudinaryConfigProperties;
import com.rally.media.service.MediaService;
import com.rally.membership.service.RallyAuthorizationService;
import com.rally.shared.exception.BadRequestException;
import com.rally.shared.exception.ForbiddenException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
