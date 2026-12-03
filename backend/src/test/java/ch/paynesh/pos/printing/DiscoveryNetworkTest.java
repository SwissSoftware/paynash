package ch.paynesh.pos.printing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import ch.paynesh.pos.common.ApiException;

/** Which network the printer search covers (add-printer-discovery, design D3). */
class DiscoveryNetworkTest {

	@ParameterizedTest
	@CsvSource({ "192.168.1.23, 192.168.1", "10.0.5.7, 10.0.5", "172.20.1.9, 172.20.1", "172.31.0.1, 172.31.0" })
	void usesTheNetworkOfTheAdminsDevice(String client, String network) {
		assertThat(DiscoveryNetwork.resolve(null, client, "172.18.0.5")).isEqualTo(network);
		assertThat(DiscoveryNetwork.resolve("", null, client)).isEqualTo(network);
	}

	@ParameterizedTest
	@ValueSource(strings = { "127.0.0.1", "0:0:0:0:0:0:0:1", "8.8.8.8", "172.32.0.1", "192.169.1.1", "300.1.1.1" })
	void anUnknownDeviceNetworkAsksForTheNetwork(String client) {
		assertThatThrownBy(() -> DiscoveryNetwork.resolve(null, null, client)).isInstanceOfSatisfying(
				ApiException.class, e -> assertThat(e.fieldErrors().get("network")).startsWith("Enter the network"));
	}

	@ParameterizedTest
	@ValueSource(strings = { "8.8.8", "192.168.1.0/24", "300.1.1", "192.168.1.5", "abc", "172.15.0" })
	void anEnteredNetworkMustBePrivateAndThreeNumbers(String given) {
		assertThatThrownBy(() -> DiscoveryNetwork.resolve(given, "192.168.1.23", null)).isInstanceOfSatisfying(
				ApiException.class, e -> assertThat(e.fieldErrors().get("network")).contains("private network"));
	}

	@ParameterizedTest
	@CsvSource({ "192.168.1, 192.168.1", "' 10.0.5 ', 10.0.5", "172.16.0, 172.16.0" })
	void anEnteredNetworkWins(String given, String network) {
		assertThat(DiscoveryNetwork.resolve(given, "192.168.7.7", "192.168.7.7")).isEqualTo(network);
	}

	@ParameterizedTest
	@CsvSource({ "'10.1.1.1, 192.168.1.23', 192.168.1" })
	void takesTheLastForwardedAddress(String header, String network) {
		assertThat(DiscoveryNetwork.resolve(null, header, "172.18.0.5")).isEqualTo(network);
	}

}
