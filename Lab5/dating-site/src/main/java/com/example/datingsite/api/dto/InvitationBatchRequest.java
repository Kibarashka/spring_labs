package com.example.datingsite.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(description = "Дані для масового надсилання запрошень від одного відправника кільком отримувачам")
public record InvitationBatchRequest(

        @Schema(description = "Id анкети відправника", example = "1")
        @NotNull(message = "Вкажіть відправника (senderId)")
        @Positive(message = "senderId має бути додатним числом")
        Long senderId,

        @ArraySchema(arraySchema = @Schema(description = "Id анкет отримувачів (1-20); запрошення створюються в цьому порядку",
                example = "[2, 3]"))
        @NotEmpty(message = "Вкажіть хоча б одного отримувача (receiverIds)")
        @Size(max = 20, message = "За один запит можна надіслати не більше 20 запрошень")
        List<@NotNull(message = "Id отримувача не може бути null")
             @Positive(message = "Id отримувача має бути додатним числом") Long> receiverIds
) {

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "Не можна надіслати запрошення самому собі")
    public boolean isSenderNotInReceivers() {
        return senderId == null || receiverIds == null || !receiverIds.contains(senderId);
    }
}
