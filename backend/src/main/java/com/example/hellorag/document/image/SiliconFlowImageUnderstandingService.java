package com.example.hellorag.document.image;

import com.example.hellorag.config.ApplicationProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Base64;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class SiliconFlowImageUnderstandingService implements DocumentImageUnderstandingService {

    private static final Logger log = LoggerFactory.getLogger(SiliconFlowImageUnderstandingService.class);

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final ApplicationProperties.ImageProcessingProperties properties;

    @Autowired
    public SiliconFlowImageUnderstandingService(RestClient.Builder restClientBuilder, ApplicationProperties applicationProperties) {
        this(restClientBuilder, applicationProperties, new ObjectMapper());
    }

    SiliconFlowImageUnderstandingService(
            RestClient.Builder restClientBuilder,
            ApplicationProperties applicationProperties,
            ObjectMapper objectMapper
    ) {
        this.restClient = restClientBuilder
                .baseUrl(applicationProperties.images().baseUrl())
                .defaultHeader("Authorization", "Bearer " + applicationProperties.images().apiKey())
                .build();
        this.objectMapper = objectMapper;
        this.properties = applicationProperties.images();
    }

    @Override
    public ImageUnderstandingResult understand(ImageUnderstandingRequest request) {
        if (!properties.enabled() || !properties.configured()) {
            return new ImageUnderstandingResult("unknown", "", "", 0d, "siliconflow");
        }

        String mimeType = request.mimeType() == null || request.mimeType().isBlank() ? "image/png" : request.mimeType();
        String dataUrl = "data:" + mimeType + ";base64," + Base64.getEncoder().encodeToString(request.bytes());

        ChatCompletionResponse response = restClient.post()
                .uri("/chat/completions")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ChatCompletionRequest(
                        properties.model(),
                        List.of(new ChatMessage(
                                "user",
                                List.of(
                                        new ContentPart("image_url", new ImageUrl(dataUrl, "high"), null),
                                        new ContentPart("text", null, promptFor(request))
                                )
                        ))
                ))
                .retrieve()
                .body(ChatCompletionResponse.class);

        if (response == null || response.choices() == null || response.choices().isEmpty()
                || response.choices().get(0).message() == null || response.choices().get(0).message().content() == null) {
            log.warn("SiliconFlow image understanding returned an empty response imagePath={}", request.imagePath());
            return new ImageUnderstandingResult("unknown", "", "", 0d, "siliconflow");
        }

        try {
            ParsedImageUnderstanding parsed = objectMapper.readValue(response.choices().get(0).message().content(), ParsedImageUnderstanding.class);
            return new ImageUnderstandingResult(
                    parsed.imageType(),
                    parsed.ocrText(),
                    parsed.imageSummary(),
                    parsed.confidence(),
                    "siliconflow"
            );
        } catch (Exception ex) {
            log.warn("Failed to parse SiliconFlow image understanding response imagePath={} error={}", request.imagePath(), ex.getMessage());
            return new ImageUnderstandingResult("unknown", "", response.choices().get(0).message().content(), 0d, "siliconflow");
        }
    }

    private String promptFor(ImageUnderstandingRequest request) {
        return properties.prompt() + "\n"
                + "Return JSON with fields: imageType, ocrText, imageSummary, confidence.\n"
                + "Section heading: " + request.headingPath() + "\n"
                + "Surrounding text: " + request.surroundingText();
    }

    private record ChatCompletionRequest(
            String model,
            List<ChatMessage> messages
    ) {
    }

    private record ChatMessage(
            String role,
            List<ContentPart> content
    ) {
    }

    private record ContentPart(
            String type,
            @JsonProperty("image_url") ImageUrl imageUrl,
            String text
    ) {
    }

    private record ImageUrl(
            String url,
            String detail
    ) {
    }

    private record ChatCompletionResponse(
            List<Choice> choices
    ) {
    }

    private record Choice(
            Message message
    ) {
    }

    private record Message(
            String content
    ) {
    }

    private record ParsedImageUnderstanding(
            String imageType,
            String ocrText,
            String imageSummary,
            Double confidence
    ) {
    }
}
