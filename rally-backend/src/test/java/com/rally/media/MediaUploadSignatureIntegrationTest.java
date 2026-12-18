package com.rally.media;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.repository.AuthActionTokenRepository;
import com.rally.auth.repository.RefreshTokenRepository;
import com.rally.auth.repository.UserRepository;
import com.rally.media.domain.MediaPurpose;
import com.rally.media.dto.UploadSignatureRequest;
import com.rally.media.service.CloudinaryConfigProperties;
import com.rally.membership.repository.MembershipRepository;
import com.rally.profile.repository.ProfileRepository;
import com.rally.rally.domain.RallyCategory;
import com.rally.rally.dto.CreateRallyRequest;
import com.rally.rally.repository.RallyRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "rally.cloudinary.cloud-name=rally-demo-cloud",
        "rally.cloudinary.api-key=123456789",
        "rally.cloudinary.api-secret=super_secret_cloudinary_key",
        "rally.cloudinary.max-file-size-bytes=4194304"
})
class MediaUploadSignatureIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private RallyRepository rallyRepository;

    @Autowired
    private AuthActionTokenRepository authActionTokenRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    void clean() {
        membershipRepository.deleteAll();
        rallyRepository.deleteAll();
        authActionTokenRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        profileRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Should issue valid SHA-1 signed Cloudinary upload payloads and enforce owner/member authorization")
    void signedUploadsAndAuthorization() throws Exception {
        mockMvc.perform(get("/api/v1/auth/session"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mediaUploadConfigured", is(true)));

        MvcResult ownerReg = mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("media-owner@example.com", "Password123!", "Media Owner"))))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie[] ownerCookies = ownerReg.getResponse().getCookies();
        UUID ownerId = UUID.fromString(
                objectMapper.readTree(ownerReg.getResponse().getContentAsString()).get("user").get("id").asText());

        MvcResult outsiderReg = mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("media-outsider@example.com", "Password123!", "Outsider"))))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie[] outsiderCookies = outsiderReg.getResponse().getCookies();

        CreateRallyRequest req = new CreateRallyRequest(
                "CrossSense",
                "Computer vision mobile assistant with showcase mockups.",
                RallyCategory.STARTUP,
                4,
                null,
                null,
                true,
                List.of()
        );
        MvcResult rallyRes = mockMvc.perform(post("/api/v1/rallies")
                        .cookie(ownerCookies)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID rallyId = UUID.fromString(
                objectMapper.readTree(rallyRes.getResponse().getContentAsString()).get("id").asText());

        // Avatar upload signature produces exact Cloudinary sorted SHA-1 digest
        MvcResult sigRes = mockMvc.perform(post("/api/v1/media/upload-signature")
                        .cookie(ownerCookies)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UploadSignatureRequest(MediaPurpose.AVATAR, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uploadUrl", is("https://api.cloudinary.com/v1_1/rally-demo-cloud/image/upload")))
                .andExpect(jsonPath("$.cloudName", is("rally-demo-cloud")))
                .andExpect(jsonPath("$.apiKey", is("123456789")))
                .andExpect(jsonPath("$.folder", is("rally/avatars/" + ownerId)))
                .andExpect(jsonPath("$.allowedFormats", is("jpg,jpeg,png,webp,gif")))
                .andExpect(jsonPath("$.maxFileSizeBytes", is(4194304)))
                .andReturn();

        JsonNode sigJson = objectMapper.readTree(sigRes.getResponse().getContentAsString());
        long timestamp = sigJson.get("timestamp").asLong();
        String expectedToSign = "allowed_formats=jpg,jpeg,png,webp,gif&folder=rally/avatars/" + ownerId
                + "&timestamp=" + timestamp + "super_secret_cloudinary_key";
        String expectedSig = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-1").digest(expectedToSign.getBytes(StandardCharsets.UTF_8)));
        assertThat(sigJson.get("signature").asText()).isEqualTo(expectedSig);

        // Owner can sign RALLY_MEDIA for their rally; outsider gets 403
        mockMvc.perform(post("/api/v1/media/upload-signature")
                        .cookie(ownerCookies)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UploadSignatureRequest(MediaPurpose.RALLY_MEDIA, rallyId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.folder", is("rally/rallies/" + rallyId)));

        mockMvc.perform(post("/api/v1/media/upload-signature")
                        .cookie(outsiderCookies)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UploadSignatureRequest(MediaPurpose.RALLY_MEDIA, rallyId))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/media/upload-signature")
                        .cookie(outsiderCookies)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UploadSignatureRequest(MediaPurpose.WORKSPACE_RESOURCE, rallyId))))
                .andExpect(status().isForbidden());

        CloudinaryConfigProperties unconfigured = new CloudinaryConfigProperties("", "", "", 5242880);
        assertThat(unconfigured.isConfigured()).isFalse();
    }
}
