package tn.himaya;

import tn.himaya.service.FleetService;
import tn.himaya.web.Server;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;

public class Main {
    public static void main(String[] args) throws Exception {
        int port = 8080;
        String env = System.getenv("PORT");
        if (env != null && !env.isBlank()) port = Integer.parseInt(env.trim());
        if (args.length > 0) port = Integer.parseInt(args[0]);

        String baseUrl = System.getProperty("himaya.baseUrl");
        if (baseUrl == null || baseUrl.isBlank()) baseUrl = System.getenv("BASE_URL");
        if (baseUrl == null || baseUrl.isBlank()) baseUrl = "http://" + lanIp() + ":" + port;

        FleetService fleet = new FleetService(baseUrl);
        new Server(fleet, port).start();

        System.out.println("==============================================");
        System.out.println(" Himaya demarre");
        System.out.println(" Ouvrir dans le navigateur : http://localhost:" + port);
        System.out.println(" Adresse utilisee dans les QR codes : " + baseUrl);
        System.out.println(" (le telephone doit etre sur le meme Wi-Fi que cet ordinateur)");
        System.out.println(" Comptes : chef / chef123   ahmed / liv123");
        System.out.println("==============================================");
    }

    private static String lanIp() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) return a.getHostAddress();
                }
            }
        } catch (Exception ignored) {
            // on retombe sur localhost
        }
        return "localhost";
    }
}
