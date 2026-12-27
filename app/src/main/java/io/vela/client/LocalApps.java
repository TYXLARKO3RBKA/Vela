package io.vela.client;

import java.util.*;

/**
 * Apps that often refuse to open with a foreign address. Only a hint for the review list:
 * nothing leaves the VPN until the user confirms it. Browsers are left out on purpose.
 */
final class LocalApps {
    static final String[] GROUPS={"Госсервисы","Банки и платежи","Связь и транспорт","Магазины и медиа","Другие местные"};
    private static final int REST=4;
    static final class Country {
        final String code,name,sites;
        private final String[][] ids=new String[REST][];
        // A trailing dot matches every app of the same publisher.
        private Country(String code,String name,String government,String banks,String transport,String shops,String sites){
            this.code=code;this.name=name;
            String[] all={government,banks,transport,shops};
            for(int i=0;i<REST;i++)ids[i]=all[i].isEmpty()?new String[0]:all[i].split(" ");
            StringBuilder b=new StringBuilder();
            for(String site:sites.split(" "))b.append(b.length()==0?"":"\n").append("direct ").append(site);
            this.sites=b.toString();
        }
        int group(String pkg){
            if(pkg==null)return -1;
            for(int i=0;i<REST;i++)for(String id:ids[i])
                if(id.endsWith(".")?pkg.startsWith(id):pkg.equals(id))return i;
            // Not on the list, but published under the national prefix.
            if(!pkg.startsWith(code+"."))return -1;
            String rest=pkg.substring(code.length()).toLowerCase(Locale.ROOT);
            if(rest.startsWith(".gov.")||rest.startsWith(".egov."))return 0;
            return rest.contains("browser")?-1:rest.contains("bank")||rest.contains("pardakht")||rest.contains("shaparak")?1:REST;
        }
        /** Carriers, shops and the rest usually work anyway, so they stay in the VPN unless ticked. */
        boolean suggested(String pkg){int g=group(pkg);return g==0||g==1;}
        /** Ticked at first: current exclusions and suggestions the user has not reviewed yet. */
        Set<String> initial(Collection<String> found,Set<String> excluded,Set<String> seen){
            Set<String> out=new HashSet<>();
            for(String pkg:found)if(excluded.contains(pkg)||suggested(pkg)&&!seen.contains(pkg))out.add(pkg);
            return out;
        }
        int count(Set<String> excluded){int n=0;for(String pkg:excluded)if(group(pkg)>=0)n++;return n;}
    }
    static final Country[] COUNTRIES={
        new Country("ru","Россия",
            "ru.rostel ru.gosuslugi. ru.mos. ru.mosgorpass ru.fns. com.gnivts.selfemployed ru.sigma.gisgkh ru.oneme.app",
            "ru.sberbankmobile ru.sberbank_sbbol com.idamob.tinkoff.android ru.tbank. ru.tinkoff. ru.vtb24.mobilebanking.android ru.vtb. "+
                "ru.alfabank.mobile.android ru.alfadirect.app ru.gazprombank.android.mobilebank.app ru.rshb.dbo ru.letobank.Prometheus "+
                "ru.sovcomcard.halva.v1 logo.com.mbanking ru.psbank. ru.raiffeisennews com.yandex.bank ru.nspk. ru.ozon.fintech.finance",
            "ru.mts.mymts ru.megafon.mlk ru.tele2.mytele2 ru.beeline.services ru.yota.android ru.rzd. ru.aeroflot ru.tutu.etrains "+
                "ru.mosmetro.metro ru.mosparking.appnew ru.yandex.taxi ru.yandex.metro ru.yandex.yandexmaps",
            "ru.ozon. com.wildberries.ru ru.beru.android com.avito.android ru.megamarket.marketplace ru.vkusvill ru.sbcs.store "+
                "ru.foodfox.client com.yandex.lavka com.lamoda.lite ru.mvideo.service ru.dns.shop.android com.vkontakte.android "+
                "com.vk.vkvideo ru.ok.android ru.rutube.app ru.yandex.music ru.vk.store",
            "gosuslugi.ru gov.ru nalog.ru mos.ru mosreg.ru nspk.ru sberbank.ru tbank.ru vtb.ru alfabank.ru gazprombank.ru rshb.ru psbank.ru"),
        new Country("kz","Казахстан","kz.mobile.mgov",
            "kz.kaspi.mobile kz.kkb.homebank kz.tsb.app24 ffinbank.MyFreedom",
            "com.kcell.mykcell kz.beeline.odp com.veon.izi","kz.rahmet.app",
            "egov.kz gov.kz kaspi.kz halykbank.kz homebank.kz"),
        new Country("by","Беларусь","",
            "com.mobicon.mbank2.belarusbank by.bpssberbank.sbol by.lwo.oplati by.alfabank.insync3 by.ibelinvestbank "+
                "com.belkartpay.belkartpay com.fmobile.technobank","","",
            "gov.by belarusbank.by prior.by belinvestbank.by"),
        new Country("uz","Узбекистан","uz.uzinfocom.","","uz.wildberries.taxi.client","uz.uzum.app","gov.uz click.uz payme.uz"),
        new Country("tr","Турция","tr.gov.turkiye.edevlet.kapisi",
            "com.ziraat.ziraatmobil com.akbank.android.apps.akbank_direkt com.garanti.cepsubesi com.pozitron.iscep com.vakifbank.mobile "+
                "com.ykb.android com.finansbank.mobile.cepsube finansbank.enpara com.teb com.tmobtech.halkbank com.ingbanktr.ingmobil","","",
            "gov.tr ziraatbank.com.tr akbank.com garantibbva.com.tr isbank.com.tr vakifbank.com.tr yapikredi.com.tr"),
        new Country("ir","Иран","",
            "com.adpdigital.mbs.ayande com.dotin.wepod com.samanpr.blu com.refahbank.dpi.android com.bki.mobilebanking.android com.mydigipay.app.android",
            "com.myirancell ir.mci.ecareapp cab.snapp.passenger cab.snapp.passenger.play taxi.tap30.passenger org.rajman.neshan.traffic.tehran.navigator",
            "com.snapp_box.android com.farsitel.bazaar com.digikala. com.aparat","gov.ir shaparak.ir bmi.ir bankmellat.ir"),
        new Country("in","Индия","",
            "com.google.android.apps.nbu.paisa.user in.org.npci.upiapp com.phonepe.app net.one97.paytm com.csam.icici.bank.imobile com.icicibank.pockets "+
                "com.sbi.upi com.axis.mobile com.snapwork.hdfc com.hdfcbank.payzapp com.bankofbaroda.upi com.idfcfirstbank.optimus com.YesBank",
            "","","gov.in nic.in onlinesbi.sbi hdfcbank.com icicibank.com"),
        new Country("ae","ОАЭ","ae.uaepass.mainapp","","","","gov.ae u.ae uaepass.ae emiratesnbd.com"),
        new Country("cn","Китай","","com.eg.android.AlipayGphone","",
            "com.jingdong.app.mall com.sankuai.meituan com.alibaba.android.rimet com.sina.weibo com.netease.cloudmusic com.ss.android.ugc.aweme",
            "gov.cn alipay.com icbc.com.cn boc.cn 12306.cn")
    };
    private LocalApps(){}
    /** The saved choice wins, then the SIM country, then the phone region. Null means the user should pick. */
    static Country choose(String... codes){
        for(String code:codes)if(code!=null)for(Country c:COUNTRIES)if(c.code.equalsIgnoreCase(code))return c;
        return null;
    }
    /** Exclusions of apps that are not on the list stay as they were. */
    static Set<String> merge(Set<String> excluded,Collection<String> shown,Set<String> ticked){
        Set<String> out=new HashSet<>(excluded);out.removeAll(shown);
        for(String pkg:shown)if(ticked.contains(pkg))out.add(pkg);
        return out;
    }
}
