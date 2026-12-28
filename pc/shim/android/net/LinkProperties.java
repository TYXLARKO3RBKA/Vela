package android.net;

import java.net.*;
import java.util.*;

public class LinkProperties {
    private final List<LinkAddress> addresses=new ArrayList<>();
    LinkProperties(Collection<InetAddress> all){for(InetAddress a:all)addresses.add(new LinkAddress(a));}
    public List<LinkAddress> getLinkAddresses(){return addresses;}
    public List<InetAddress> getDnsServers(){return Collections.emptyList();}
    public List<RouteInfo> getRoutes(){return Collections.emptyList();}
    public String getInterfaceName(){return null;}
    public int getMtu(){return 0;}
}
