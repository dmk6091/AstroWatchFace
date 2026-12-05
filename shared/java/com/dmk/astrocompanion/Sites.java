package com.dmk.astrocompanion;

/** Offline lists of caves / rock-cut sites and wildlife sanctuaries, national parks and bird sanctuaries across India.
 *  Used when the map server is down. Coordinates are approximate (a sanctuary is its middle, good to a few km). */
final class Sites {
    private Sites() {}

    // name|lat|lon
    private static final String[] CAVES = {
        "Karla Caves|18.7835|73.4707", "Bhaja Caves|18.7245|73.4741", "Bedse Caves|18.7348|73.5434", "Lenyadri Caves|19.2316|73.8700",
        "Manmodi Caves|19.2090|73.8750", "Pataleshwar Cave|18.5230|73.8470", "Pandavleni Caves|19.9423|73.7479",
        "Ajanta Caves|20.5519|75.7033", "Ellora Caves|20.0268|75.1790", "Aurangabad Caves|19.9118|75.3180", "Pitalkhora Caves|20.3935|75.2930",
        "Elephanta Caves|18.9633|72.9315", "Kanheri Caves|19.2058|72.9060", "Mahakali Caves|19.1320|72.8700", "Jogeshwari Caves|19.1357|72.8570",
        "Mandapeshwar Caves|19.2260|72.8560", "Kadri Caves|12.8830|74.8540", "Badami Caves|15.9200|75.6800", "Aihole Caves|16.0210|75.8830",
        "Belum Caves|15.1020|78.1100", "Undavalli Caves|16.4970|80.5800", "Mogalrajapuram Caves|16.5190|80.6600", "Borra Caves|18.2810|83.0360",
        "Mamallapuram Caves|12.6170|80.1930", "Sittanavasal Cave|10.4830|78.6590", "Udayagiri Caves|20.2620|85.7850", "Khandagiri Caves|20.2610|85.7770",
        "Barabar Caves|25.0090|85.0630", "Kotumsar Cave|18.8470|81.9560", "Bhimbetka Rock Shelters|22.9370|77.6120", "Udayagiri Caves MP|23.5360|77.7870",
        "Bagh Caves|22.3633|74.8001", "Uparkot Caves|21.5250|70.4600", "Amarnath Cave|34.2140|75.5000", "Vaishno Devi Cave|33.0300|74.9490",
        "Masroor Rock Temples|31.8140|76.1520", "Krem Mawmluh|25.2630|91.7030", "Siju Cave|25.3300|90.6800", "Mawsmai Cave|25.2570|91.7300",
        "Edakkal Caves|11.6270|76.2340", "Guntupalli Caves|16.9970|81.1050", "Ravan Phadi Cave|16.0210|75.8830", "Junnar Shivneri Caves|19.1996|73.8610",
        "Thanale Caves|18.5250|73.2800", "Dhamnar Caves|24.2800|75.5250", "Jogimara Caves|23.0000|83.1000", "Sita Gufa|18.9600|80.7500",
        "Gupteshwar Cave|18.9100|82.9400",
        // smaller and natural caves (approximate places)
        "Kavala Caves|15.2000|74.5900", "Yana Caves|14.5800|74.5600", "Kondana Caves|18.8800|73.3500", "Kuda Caves|18.3360|72.9630",
        "Gandharpale Caves|18.1100|73.4600", "Agashiv Caves|17.2800|74.2000", "Kedareshwar Cave|19.3890|73.7770", "Panhale Kaji Caves|17.1700|73.2350",
        "Dharashiv Caves|18.1900|76.0300", "Jogai Caves|18.7270|76.3880", "Arvalem Caves|15.5890|74.0080", "Khandepar Caves|15.4300|74.0000",
        "Rivona Caves|15.1330|74.0470", "Kallil Cave|10.0850|76.4540", "Keelakuilkudi Caves|9.9640|78.0700", "Kazhugumalai Caves|9.1470|77.7030",
        "Narthamalai Caves|10.5360|78.7430", "Thirumayam Caves|10.2600|78.7600", "Yaganti Caves|15.3400|78.2600", "Pachmarhi Pandav Caves|22.4600|78.4300",
        "Gopachal Jain Caves|26.2300|78.1650", "Gupt Godavari Caves|25.1380|80.8130", "Talaja Caves|21.3500|72.0300", "Robbers Cave|30.3700|78.0700",
        "Tapkeshwar Cave|30.3330|78.0140", "Patal Bhuvaneshwar|29.8290|80.0570", "Mawjymbuin Cave|25.2790|91.5740",
 "Kailash Cave|19.0300|81.9000", "Tabo Caves|32.0950|78.3830", "Hampi Pampa Caves|15.3350|76.4600",
    };

    // name|lat|lon
    private static final String[] SANCT = {
        // Maharashtra
        "Sanjay Gandhi NP|19.2147|72.9106", "Tadoba Andhari TR|20.2000|79.4200", "Pench Maharashtra|21.7000|79.2900", "Navegaon NP|21.0900|80.1500",
        "Nagzira WS|21.2300|80.1000", "Melghat TR|21.4000|77.2500", "Bhimashankar WS|19.0700|73.5400", "Koyna WS|17.4000|73.7500",
        "Radhanagari WS|16.4000|73.9500", "Chandoli NP|17.1000|73.8000", "Phansad WS|18.4000|73.1000", "Karnala Bird Sanctuary|18.8900|73.1100",
        "Tungareshwar WS|19.4000|72.9300", "Mayureshwar Supe WS|18.2000|74.3800", "Bor WS|20.8600|78.7700", "Nannaj Bustard WS|17.8500|75.7000",
        "Jayakwadi Bird Sanctuary|19.4900|75.3700", "Lonar WS|19.9800|76.5100", "Tansa WS|19.5200|73.3200", "Malvan Marine WS|16.0500|73.4600",
        "Thane Creek Flamingo WS|19.0000|72.9500", "Kalsubai Harishchandragad WS|19.5900|73.7500", "Dnyanganga WS|20.4300|76.1000", "Yawal WS|21.4000|75.8000",
        "Sagareshwar WS|17.1500|74.3000",
        // Goa
        "Bhagwan Mahavir WS|15.3800|74.2500", "Mollem NP|15.3900|74.2800", "Cotigao WS|15.0900|74.1600", "Salim Ali Bird Sanctuary|15.5100|73.9200", "Bondla WS|15.4400|74.1000",
        // Karnataka
        "Bandipur NP|11.6700|76.6300", "Nagarhole NP|12.0000|76.1000", "Bannerghatta NP|12.8000|77.5700", "Dandeli WS|15.2000|74.5000",
        "Kudremukh NP|13.2500|75.2500", "Bhadra WS|13.6700|75.6500", "BRT WS|11.9500|77.1500", "Ranganathittu Bird Sanctuary|12.4200|76.6600",
        "Anshi NP|14.9000|74.4000", "Sharavathi WS|14.1500|74.8500", "Pushpagiri WS|12.5000|75.7000", "Talakaveri WS|12.3800|75.5000",
        "Mookambika WS|13.8500|74.8000", "Shettihalli WS|13.7700|75.2000", "Daroji Bear WS|15.2500|76.5500",
        // Kerala
        "Periyar TR|9.4700|77.2400", "Eravikulam NP|10.2000|77.0500", "Silent Valley NP|11.0800|76.4500", "Wayanad WS|11.7000|76.2500",
        "Parambikulam TR|10.4000|76.7000", "Thattekad Bird Sanctuary|10.1300|76.7000", "Neyyar WS|8.5300|77.1500", "Peppara WS|8.6500|77.1500",
        "Chinnar WS|10.3000|77.2000", "Aralam WS|11.9500|75.8000", "Idukki WS|9.8500|77.0000",
        // Tamil Nadu / Puducherry
        "Mudumalai NP|11.5700|76.5300", "Indira Gandhi (Anamalai) NP|10.3500|77.0000", "Mukurthi NP|11.3200|76.5500", "Kalakad Mundanthurai TR|8.6000|77.3500",
        "Guindy NP|13.0050|80.2350", "Vedanthangal Bird Sanctuary|12.5370|79.8630", "Point Calimere WS|10.3000|79.8500", "Sathyamangalam TR|11.5300|77.2000",
        "Gulf of Mannar Marine NP|9.0500|79.1000", "Pulicat Lake Bird Sanctuary|13.6500|80.1500",
        // Andhra / Telangana
        "Nagarjunsagar Srisailam TR|16.0000|79.0000", "Kawal TR|19.0000|78.8000", "Eturnagaram WS|18.3200|80.3500", "Papikonda NP|17.4500|81.6000",
        "Coringa WS|16.8000|82.3000", "Pocharam WS|17.9800|78.3000", "Kolleru Bird Sanctuary|16.6200|81.2000", "Sri Venkateswara NP|13.7000|79.4000",
        "Nelapattu Bird Sanctuary|13.9500|79.9500", "Mrugavani NP|17.3000|78.3000",
        // Odisha
        "Simlipal NP|21.8000|86.3500", "Bhitarkanika NP|20.7200|86.8700", "Nalabana Bird Sanctuary|19.7000|85.3200", "Satkosia TR|20.7000|84.8500",
        "Chandaka WS|20.3500|85.7500", "Debrigarh WS|21.4500|83.7500", "Sunabeda WS|20.3000|82.7000", "Gahirmatha Marine WS|20.7000|87.0000",
        // West Bengal / Sikkim
        "Sundarbans NP|21.9500|88.8500", "Jaldapara NP|26.7000|89.3500", "Gorumara NP|26.7200|88.8100", "Buxa TR|26.6700|89.5700",
        "Singalila NP|27.0000|88.0000", "Neora Valley NP|27.0900|88.7000", "Khangchendzonga NP|27.7000|88.2000", "Fambong Lho WS|27.3000|88.5000",
        // Bihar / Jharkhand
        "Valmiki TR|27.4500|84.0000", "Kaimur WS|24.9000|83.5000", "Betla NP|23.8800|84.1900", "Hazaribagh WS|24.0500|85.4000", "Dalma WS|22.9000|86.2000",
        // Uttar Pradesh
        "Dudhwa NP|28.5000|80.6500", "National Chambal WS|26.7000|78.8000", "Katarniaghat WS|28.3000|81.1000", "Kishanpur WS|28.5500|80.2500",
        "Pilibhit TR|28.7000|79.9000", "Nawabganj Bird Sanctuary|26.7000|80.8000", "Chandraprabha WS|25.0000|83.2000",
        // Uttarakhand
        "Jim Corbett NP|29.5300|78.7700", "Rajaji NP|30.0000|78.2000", "Nanda Devi NP|30.4000|79.9000", "Valley of Flowers NP|30.7200|79.6000",
        "Govind Pashu Vihar|31.0000|78.3000", "Askot WS|29.8000|80.3000", "Binsar WS|29.7000|79.7500", "Kedarnath WS|30.5500|79.2000", "Gangotri NP|30.9000|78.9000",
        // Himachal / J&K / Ladakh
        "Great Himalayan NP|31.7500|77.5500", "Pin Valley NP|31.9000|78.0000", "Chail WS|30.9500|77.2000", "Renuka WS|30.6000|77.4500", "Simbalbara WS|30.4500|77.4000",
        "Dachigam NP|34.1000|75.0000", "Hemis NP|33.9000|77.3500", "Kishtwar NP|33.4000|75.9000", "Changthang WS|33.5000|78.5000", "Overa Aru WS|34.0000|75.3000",
        "Hokersar WS|34.1000|74.7000",
        // Punjab / Haryana / Delhi
        "Harike WS|31.1700|74.9500", "Abohar WS|30.0000|74.2000", "Sultanpur NP|28.4600|76.9000", "Bhindawas WS|28.5000|76.5500", "Kalesar NP|30.4500|77.3500",
        "Sukhna WS|30.7500|76.8200", "Asola Bhatti WS|28.4800|77.2500", "Okhla Bird Sanctuary|28.5500|77.3000",
        // Rajasthan
        "Ranthambore NP|26.0200|76.5000", "Sariska TR|27.3300|76.4300", "Keoladeo NP|27.1650|77.5200", "Desert NP|26.9500|70.7500", "Mount Abu WS|24.6000|72.7500",
        "Kumbhalgarh WS|25.1500|73.5800", "Jaisamand WS|24.2500|74.0000", "Bhensrodgarh WS|24.9000|75.4000", "Mukundra Hills TR|24.9000|76.0000",
        "Tal Chhapar WS|27.8000|74.4300", "Sitamata WS|24.1000|74.4000", "Jawai Leopard Reserve|25.1500|73.1500",
        // Gujarat
        "Gir NP|21.1300|70.8000", "Marine NP Jamnagar|22.4500|69.9000", "Velavadar NP|22.0300|72.0000", "Wild Ass WS|23.5000|71.5000", "Nal Sarovar Bird Sanctuary|22.8000|72.0300",
        "Narayan Sarovar WS|23.7000|68.8000", "Jambughoda WS|22.4000|73.8000", "Purna WS|21.0000|73.3000", "Shoolpaneshwar WS|21.8500|73.6000",
        "Barda WS|21.9500|69.7000", "Kutch Desert WS|23.6000|70.5000",
        // Madhya Pradesh / Chhattisgarh
        "Kanha NP|22.3300|80.6100", "Bandhavgarh NP|23.7000|81.0000", "Pench MP|21.6500|79.3000", "Satpura NP|22.4800|78.3000", "Panna NP|24.7300|80.0000",
        "Sanjay Dubri TR|24.0000|81.5000", "Madhav NP|25.4300|77.6500", "Van Vihar NP|23.2400|77.3800", "Kuno NP|25.7000|77.3000",
        "Ghatigaon WS|26.0000|78.0000", "Bori WS|22.5000|78.3000", "Ratapani WS|23.1000|77.8000", "Nauradehi WS|23.7000|79.0000",
        "Indravati NP|19.1000|80.7000", "Achanakmar WS|22.4000|81.7000", "Udanti Sitanadi TR|20.2000|82.0000", "Guru Ghasidas NP|23.4000|82.2000",
        "Kanger Ghati NP|18.9000|81.9000", "Barnawapara WS|21.4000|82.5000",
        // Northeast
        "Kaziranga NP|26.5800|93.4000", "Manas NP|26.6600|90.9500", "Nameri NP|26.9500|92.8500", "Orang NP|26.5000|92.3000", "Dibru Saikhowa NP|27.6000|95.4000",
        "Pobitora WS|26.2000|92.0000", "Gibbon WS|26.7000|94.4000", "Namdapha NP|27.5000|96.4000", "Mouling NP|28.5000|94.8000", "Pakke TR|27.1000|92.9500",
        "Eaglenest WS|27.1000|92.4000", "Dampa TR|23.5000|92.4000", "Murlen NP|23.5000|93.3000", "Keibul Lamjao NP|24.5000|93.8500", "Balphakram NP|25.2500|90.8000",
        "Nokrek NP|25.4500|90.3000", "Intanki NP|25.7000|93.5000", "Sepahijala WS|23.6500|91.3000", "Clouded Leopard NP|24.0000|91.8000", "Trishna WS|23.5000|91.5000",
        // Andaman & Nicobar
        "Mahatma Gandhi Marine NP|11.5800|92.6000", "Saddle Peak NP|13.2300|92.9000", "Campbell Bay NP|7.0000|93.8500", "Mount Harriet NP|11.7500|92.7000",
    };

    /** Nearest entry within maxKm as "name|km", or "" if none. */
    private static String nearest(String[] t, double lat, double lon, double maxKm) {
        String best = "";
        double bd = maxKm;
        for (String s : t) {
            String[] f = s.split("\\|");
            double d = Quakes.km(Double.parseDouble(f[1]), Double.parseDouble(f[2]), lat, lon);
            if (d < bd) {
                bd = d;
                best = f[0] + "|" + Math.round(d) + "|" + Astro.dir8(Trail.bearing(lat, lon, Double.parseDouble(f[1]), Double.parseDouble(f[2])));
            }
        }
        return best;
    }

    static String cave(double lat, double lon) {
        String r = nearest(CAVES, lat, lon, 150);
        if (r.isEmpty()) return "";
        String[] f = r.split("\\|");
        return f[0] + "|" + f[1] + "|C|" + f[2];   // name|km|C|direction
    }

    static String sanctuary(double lat, double lon) {
        return nearest(SANCT, lat, lon, 150);
    }
}
