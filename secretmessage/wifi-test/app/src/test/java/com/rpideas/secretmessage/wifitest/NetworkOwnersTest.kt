package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class NetworkOwnersTest {
    @Test
    fun privateAndCarrierNatRangesDoNotClaimAPublicOwner() {
        val lan = NetworkOwners.describe("192.168.10.100", "This phone")
        assertEquals("Private network address", lan.owner)
        assertTrue(lan.evidence.contains("no public owner"))
        val cgnat = NetworkOwners.describe("100.99.40.211", "Mobile network")
        assertEquals("Carrier-grade NAT private range", cgnat.owner)
        assertTrue(cgnat.evidence.contains("RFC 6598"))
    }

    @Test
    fun rdapRegistrationIsNamedAsNetworkEvidenceNotSubscriberIdentity() {
        val registration = NetworkOwners.Registration(
            address = "117.242.209.10",
            name = "Example Networks",
            handle = "EXAMPLE-IN",
            range = "117.242.208.0 – 117.242.211.255",
            country = "IN",
            type = "ALLOCATED PA",
            source = "https://rdap.apnic.net/ip/117.242.209.10",
        )
        val owner = NetworkOwners.describe("117.242.209.10", "This phone", registration = registration)
        assertEquals("Example Networks", owner.owner)
        assertTrue(owner.evidence.contains("not subscriber identity"))
        assertTrue(owner.line().contains("country IN"))
        assertTrue(owner.line().contains("EXAMPLE-IN"))
    }

    @Test
    fun anUnknownPublicOwnerIsAdmittedRatherThanGuessedFromARange() {
        val owner = NetworkOwners.describe("203.0.113.44", "Relay")
        assertEquals("Owner not verified", owner.owner)
        assertTrue(owner.evidence.contains("not guessed"))
    }

    @Test
    fun endpointPortsAreRemovedOnlyForClassification() {
        assertEquals("104.16.0.1", NetworkOwners.bareAddress("104.16.0.1:50000"))
        assertEquals("2001:db8::1", NetworkOwners.bareAddress("[2001:db8::1]:443"))
        assertEquals("2001:db8::1", NetworkOwners.bareAddress("2001:db8::1"))
        assertTrue(NetworkOwners.isPrivate("fd00::1"))
        assertFalse(NetworkOwners.isPrivate("104.16.0.1"))
    }

    @Test
    fun liveRelayAndSelectedCallEndpointsAreIncludedWithTheirRoles() {
        val pair = DirectSelectedCandidatePair(
            localType = DirectCandidateType.RELAY,
            remoteType = DirectCandidateType.RELAY,
            local = DirectCandidateEndpoint("104.16.0.1", 50000),
            remote = DirectCandidateEndpoint("104.16.0.2", 50001),
            protocol = DirectCandidateProtocol.UDP,
            state = DirectCandidatePairState.SUCCEEDED,
            nominated = true,
            writable = true,
            bytesSent = 100,
            bytesReceived = 200,
        )
        val owners = NetworkOwners.owners(
            localAddresses = emptyList(),
            publicAddresses = emptyList(),
            relayResolved = emptyList(),
            stunHosts = emptyList(),
            stunResolved = emptyList(),
            turnHosts = emptyList(),
            turnResolved = emptyList(),
            dnsServers = emptyList(),
            registrations = emptyMap(),
            liveRelay = ConnectionFacts.TlsHandshake(remoteAddress = "104.16.0.3"),
            mediaPairs = listOf(pair),
        )
        assertTrue(owners.any { it.address == "104.16.0.3" && it.role == "Live relay socket peer" })
        assertTrue(owners.any { it.address == "104.16.0.1" && it.role == "Selected local call endpoint" })
        assertTrue(owners.any { it.address == "104.16.0.2" && it.role == "Selected remote call endpoint" })
    }

    @Test
    fun configuredServiceNamesAreNotPresentedAsRdapProof() {
        val owners = NetworkOwners.owners(
            localAddresses = emptyList(),
            publicAddresses = emptyList(),
            relayResolved = emptyList(),
            stunHosts = listOf("stun:stun.cloudflare.com:3478"),
            stunResolved = emptyList(),
            turnHosts = emptyList(),
            turnResolved = emptyList(),
            dnsServers = emptyList(),
            registrations = emptyMap(),
        )
        assertEquals(1, owners.size)
        assertTrue(owners.single().owner.contains("configured service name"))
        assertTrue(owners.single().evidence.contains("not an ownership lookup"))
    }
}
