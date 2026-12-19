package com.nothinghapp.core

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.nothinghapp.model.AppSettings
import com.nothinghapp.model.ProtocolType
import com.nothinghapp.model.RoutingMode
import com.nothinghapp.model.ServerProfile

object XrayConfigBuilder {
    private val gson = GsonBuilder().setPrettyPrinting().create()

    fun build(profile: ServerProfile, settings: AppSettings): String {
        val root = JsonObject()
        root.add("log", JsonObject().apply { addProperty("loglevel", "warning") })
        root.add("stats", JsonObject())

        val dns = JsonObject().apply {
            val servers = JsonArray().apply {
                if (settings.enableFakeDns) add("fakedns")
                add("1.1.1.1")
                add("8.8.8.8")
                if (settings.routingMode == RoutingMode.BYPASS_RU) {
                    add(JsonObject().apply {
                        addProperty("address", "77.88.8.8")
                        add("domains", JsonArray().apply { add("geosite:category-ru") })
                    })
                }
            }
            add("servers", servers)
        }
        root.add("dns", dns)

        if (settings.enableFakeDns) {
            root.add("fakedns", JsonArray().apply {
                add(JsonObject().apply {
                    addProperty("ipPool", "198.18.0.0/15")
                    addProperty("poolSize", 65535)
                })
            })
        }

        val listenIp = if (settings.allowLan) "0.0.0.0" else "127.0.0.1"
        val sniffingObj = JsonObject().apply {
            addProperty("enabled", settings.enableSniffing)
            add("destOverride", JsonArray().apply {
                add("http"); add("tls"); add("quic")
                if (settings.enableFakeDns) add("fakedns")
            })
            addProperty("routeOnly", true)
        }

        root.add("inbounds", JsonArray().apply {
            add(JsonObject().apply {
                addProperty("tag", "socks-in")
                addProperty("port", settings.socksPort)
                addProperty("listen", listenIp)
                addProperty("protocol", "socks")
                add("settings", JsonObject().apply {
                    addProperty("auth", "noauth")
                    addProperty("udp", true)
                })
                add("sniffing", sniffingObj)
            })
            add(JsonObject().apply {
                addProperty("tag", "http-in")
                addProperty("port", settings.httpPort)
                addProperty("listen", listenIp)
                addProperty("protocol", "http")
                add("sniffing", sniffingObj)
            })
        })

        val outbounds = JsonArray()
        outbounds.add(buildProxyOutbound(profile, settings))

        if (settings.enableFragment || settings.enableUdpNoise) {
            outbounds.add(JsonObject().apply {
                addProperty("tag", "fragment-out")
                addProperty("protocol", "freedom")
                add("settings", JsonObject().apply {
                    if (settings.enableFragment) {
                        add("fragment", JsonObject().apply {
                            addProperty("packets", settings.fragmentPackets)
                            addProperty("length", settings.fragmentLength)
                            addProperty("interval", settings.fragmentInterval)
                        })
                    }
                    if (settings.enableUdpNoise) {
                        add("noises", JsonArray().apply {
                            add(JsonObject().apply {
                                addProperty("type", "rand")
                                addProperty("packet", "10-50")
                                addProperty("delay", "10-20")
                            })
                        })
                    }
                })
            })
        }

        outbounds.add(JsonObject().apply { addProperty("tag", "direct"); addProperty("protocol", "freedom") })
        outbounds.add(JsonObject().apply { addProperty("tag", "block"); addProperty("protocol", "blackhole") })
        root.add("outbounds", outbounds)

        val rules = JsonArray()
        if (settings.blockAds) {
            rules.add(JsonObject().apply {
                addProperty("type", "field")
                add("domain", JsonArray().apply { add("geosite:category-ads-all") })
                addProperty("outboundTag", "block")
            })
        }
        if (settings.routingMode != RoutingMode.GLOBAL) {
            rules.add(JsonObject().apply {
                addProperty("type", "field")
                add("ip", JsonArray().apply { add("geoip:private") })
                addProperty("outboundTag", "direct")
            })
        }
        if (settings.routingMode == RoutingMode.BYPASS_RU) {
            rules.add(JsonObject().apply {
                addProperty("type", "field")
                add("domain", JsonArray().apply { add("geosite:category-ru") })
                addProperty("outboundTag", "direct")
            })
            rules.add(JsonObject().apply {
                addProperty("type", "field")
                add("ip", JsonArray().apply { add("geoip:ru") })
                addProperty("outboundTag", "direct")
            })
        }
        rules.add(JsonObject().apply {
            addProperty("type", "field")
            addProperty("network", "tcp,udp")
            addProperty("outboundTag", "proxy")
        })

        root.add("routing", JsonObject().apply {
            addProperty("domainStrategy", "IPIfNonMatch")
            add("rules", rules)
        })

        return gson.toJson(root)
    }

    private fun buildProxyOutbound(p: ServerProfile, settings: AppSettings): JsonObject {
        val out = JsonObject()
        out.addProperty("tag", "proxy")
        when (p.protocol) {
            ProtocolType.VLESS -> {
                out.addProperty("protocol", "vless")
                out.add("settings", JsonObject().apply {
                    add("vnext", JsonArray().apply {
                        add(JsonObject().apply {
                            addProperty("address", p.address)
                            addProperty("port", p.port)
                            add("users", JsonArray().apply {
                                add(JsonObject().apply {
                                    addProperty("id", p.uuidOrPass)
                                    addProperty("encryption", "none")
                                    if (p.flow.isNotEmpty() && p.network == "tcp") addProperty("flow", p.flow)
                                })
                            })
                        })
                    })
                })
            }
            ProtocolType.VMESS -> {
                out.addProperty("protocol", "vmess")
                out.add("settings", JsonObject().apply {
                    add("vnext", JsonArray().apply {
                        add(JsonObject().apply {
                            addProperty("address", p.address)
                            addProperty("port", p.port)
                            add("users", JsonArray().apply {
                                add(JsonObject().apply {
                                    addProperty("id", p.uuidOrPass)
                                    addProperty("alterId", 0)
                                    addProperty("security", "auto")
                                })
                            })
                        })
                    })
                })
            }
            ProtocolType.TROJAN -> {
                out.addProperty("protocol", "trojan")
                out.add("settings", JsonObject().apply {
                    add("servers", JsonArray().apply {
                        add(JsonObject().apply {
                            addProperty("address", p.address)
                            addProperty("port", p.port)
                            addProperty("password", p.uuidOrPass)
                        })
                    })
                })
            }
            ProtocolType.SHADOWSOCKS -> {
                out.addProperty("protocol", "shadowsocks")
                out.add("settings", JsonObject().apply {
                    add("servers", JsonArray().apply {
                        add(JsonObject().apply {
                            addProperty("address", p.address)
                            addProperty("port", p.port)
                            addProperty("method", p.ssMethod)
                            addProperty("password", p.uuidOrPass)
                        })
                    })
                })
            }
            ProtocolType.SOCKS5 -> {
                out.addProperty("protocol", "socks")
                out.add("settings", JsonObject().apply {
                    add("servers", JsonArray().apply {
                        add(JsonObject().apply {
                            addProperty("address", p.address)
                            addProperty("port", p.port)
                            if (p.socksUser.isNotEmpty()) {
                                add("users", JsonArray().apply {
                                    add(JsonObject().apply {
                                        addProperty("user", p.socksUser)
                                        addProperty("pass", p.uuidOrPass)
                                    })
                                })
                            }
})
})
})
}
ProtocolType.HYSTERIA2 -> {
out.addProperty("protocol", "hysteria")
out.add("settings", JsonObject().apply {
addProperty("version", 2)
addProperty("address", p.address)
addProperty("port", p.port)
})
}
}
val stream = JsonObject()
val netType = if (p.protocol == ProtocolType.HYSTERIA2) "hysteria" else p.network
stream.addProperty("network", netType)
stream.addProperty("security", p.security)
if (p.security == "tls") {
stream.add("tlsSettings", JsonObject().apply {
addProperty("serverName", p.sni.ifEmpty { p.address })
addProperty("fingerprint", p.fingerprint.ifEmpty { "chrome" })
addProperty("allowInsecure", p.allowInsecure)
})
} else if (p.security == "reality") {
stream.add("realitySettings", JsonObject().apply {
addProperty("serverName", p.sni.ifEmpty { p.address })
addProperty("fingerprint", p.fingerprint.ifEmpty { "chrome" })
addProperty("publicKey", p.publicKey)
addProperty("shortId", p.shortId)
addProperty("spiderX", p.spiderX.ifEmpty { "/" })
})
}
when (netType) {
"ws" -> stream.add("wsSettings", JsonObject().apply {
addProperty("path", p.path.ifEmpty { "/" })
if (p.hostHeader.isNotEmpty()) {
add("headers", JsonObject().apply { addProperty("Host", p.hostHeader) })
}
})
"grpc" -> stream.add("grpcSettings", JsonObject().apply {
addProperty("serviceName", p.serviceName)
addProperty("multiMode", true)
})
"httpupgrade" -> stream.add("httpupgradeSettings", JsonObject().apply {
addProperty("path", p.path.ifEmpty { "/" })
if (p.hostHeader.isNotEmpty()) addProperty("host", p.hostHeader)
})
"xhttp", "splithttp" -> stream.add("xhttpSettings", JsonObject().apply {
addProperty("path", p.path.ifEmpty { "/" })
if (p.hostHeader.isNotEmpty()) addProperty("host", p.hostHeader)
})
"hysteria" -> stream.add("hysteriaSettings", JsonObject().apply {
addProperty("version", 2)
addProperty("auth", p.uuidOrPass)
})
}
if (settings.enableFragment || settings.enableUdpNoise) {
stream.add("sockopt", JsonObject().apply { addProperty("dialerProxy", "fragment-out") })
}
out.add("streamSettings", stream)
if (settings.enableMux && p.flow.isEmpty()) {
out.add("mux", JsonObject().apply {
addProperty("enabled", true)
addProperty("concurrency", settings.muxConcurrency)
})
}
return out
}
}
