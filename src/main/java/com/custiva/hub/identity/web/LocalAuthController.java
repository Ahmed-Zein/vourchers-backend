package com.custiva.hub.identity.web;

import com.custiva.hub.identity.application.PasswordSignInService;
import com.custiva.hub.identity.application.SentOtpCodes;
import com.custiva.hub.identity.domain.EgyptianMobile;
import com.custiva.hub.identity.domain.EmailAddress;
import com.custiva.hub.identity.web.AuthMessages.PasswordSignInRequest;
import com.custiva.hub.identity.web.AuthMessages.PasswordSignUpRequest;
import com.custiva.hub.identity.web.AuthMessages.SentCodeResponse;
import com.custiva.hub.identity.web.AuthMessages.SessionResponse;
import com.custiva.hub.shared.domain.NotFoundException;
import jakarta.validation.Valid;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Sign-in without Google or SMS, for local development. Must stay local: {@link #latestCode} lets anyone sign in as
 * any phone.
 */
@RestController
@Profile("local")
@RequestMapping("/auth")
class LocalAuthController {

	private final PasswordSignInService passwords;

	private final SentOtpCodes codes;

	private final SessionResponses responses;

	LocalAuthController(PasswordSignInService passwords, SentOtpCodes codes, SessionResponses responses) {
		this.passwords = passwords;
		this.codes = codes;
		this.responses = responses;
	}

	@PostMapping("/password/sign-up")
	@ResponseStatus(HttpStatus.CREATED)
	SessionResponse signUp(@Valid @RequestBody PasswordSignUpRequest request) {
		return responses.of(passwords.signUp(new EmailAddress(request.email()), request.password()));
	}

	@PostMapping("/password/sign-in")
	SessionResponse signIn(@Valid @RequestBody PasswordSignInRequest request) {
		return responses.of(passwords.signIn(new EmailAddress(request.email()), request.password()));
	}

	/** The phone is in the path because an unescaped {@code +} in a query string means a space. */
	@GetMapping("/otp/codes/{phone}")
	SentCodeResponse latestCode(@PathVariable String phone) {
		EgyptianMobile mobile = new EgyptianMobile(phone);
		return codes.latest(mobile)
			.map(code -> new SentCodeResponse(mobile.value(), code))
			.orElseThrow(() -> new NotFoundException("OTP_CODE_NOT_FOUND",
					"No code was sent to this phone since the app started."));
	}

}
