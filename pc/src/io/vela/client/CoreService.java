package io.vela.client;

/** Names of the roles a core may have. On a computer every core is a process of its own. */
class CoreService {
    static final class Proxy extends CoreService {}
    static final class Helper extends CoreService {}
    static final class Probe extends CoreService {}
}
