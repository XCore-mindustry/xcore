package org.xcore.plugin.security.alts;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IpNetworksTest {

    @Test
    void ipv4IsKeptAndItsNetworkIsTheSlash24() {
        assertThat(IpNetworks.address("203.0.113.7")).isEqualTo("203.0.113.7");
        assertThat(IpNetworks.network("203.0.113.7")).isEqualTo("203.0.113.0/24");
    }

    @Test
    void ipv6IsCutToItsSlash64AndItsNetworkIsTheSlash48() {
        assertThat(IpNetworks.address("2001:db8:1:2:aaaa:bbbb:cccc:dddd")).isEqualTo("2001:db8:1:2::/64");
        assertThat(IpNetworks.network("2001:db8:1:2:aaaa:bbbb:cccc:dddd")).isEqualTo("2001:db8:1::/48");
    }

    @Test
    void mappedIpv4IsTheSameAddress() {
        assertThat(IpNetworks.address("::ffff:198.51.100.4")).isEqualTo("198.51.100.4");
        assertThat(IpNetworks.address("/198.51.100.4")).isEqualTo("198.51.100.4");
    }

    @Test
    void sharedRangesHaveNoNetwork() {
        assertThat(IpNetworks.network("192.168.1.5")).isNull();
        assertThat(IpNetworks.network("10.0.0.1")).isNull();
        assertThat(IpNetworks.network("100.64.3.2")).isNull();
        assertThat(IpNetworks.network("127.0.0.1")).isNull();
        assertThat(IpNetworks.network("fd00::1")).isNull();
        assertThat(IpNetworks.address("192.168.1.5")).isEqualTo("192.168.1.5");
    }

    @Test
    void namesAreNeverResolved() {
        assertThat(IpNetworks.address("example.com")).isNull();
        assertThat(IpNetworks.address("1.2.3")).isNull();
        assertThat(IpNetworks.address(null)).isNull();
        assertThat(IpNetworks.address("")).isNull();
    }
}
