package com.custiva.hub.locations.web;

import com.custiva.hub.locations.Locations;
import com.custiva.hub.shared.web.DataResponse;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/locations")
class LocationController {

	private final Locations locations;

	LocationController(Locations locations) {
		this.locations = locations;
	}

	@GetMapping("/countries")
	DataResponse<Locations.Country> countries() {
		return new DataResponse<>(locations.countries());
	}

	@GetMapping("/governorates")
	DataResponse<Locations.Place> governorates(@RequestParam String countryCode) {
		return new DataResponse<>(locations.governorates(countryCode));
	}

	@GetMapping("/cities")
	DataResponse<Locations.Place> cities(@RequestParam String governorateId) {
		return new DataResponse<>(locations.cities(governorateId));
	}

}
