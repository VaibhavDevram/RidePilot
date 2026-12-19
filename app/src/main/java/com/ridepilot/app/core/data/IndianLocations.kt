package com.ridepilot.app.core.data

/**
 * Complete directory of all 28 Indian States and 8 Union Territories
 * mapped to their major cities for compulsory State -> City selection.
 */
object IndianLocations {

    val statesAndCities: Map<String, List<String>> = linkedMapOf(
        "Maharashtra" to listOf(
            "Mumbai", "Pune", "Thane", "Navi Mumbai", "Kalyan-Dombivli", "Ulhasnagar",
            "Ambernath", "Badlapur", "Vasai-Virar", "Mira-Bhayandar", "Panvel",
            "Nagpur", "Nashik", "Chhatrapati Sambhajinagar", "Solapur", "Kolhapur",
            "Sangli", "Satara", "Ahmednagar", "Jalgaon", "Amravati", "Akola",
            "Nanded", "Latur", "Dhule", "Chandrapur", "Ratnagiri", "Palghar"
        ),
        "Delhi" to listOf(
            "New Delhi", "Central Delhi", "South Delhi", "North Delhi", "East Delhi",
            "West Delhi", "Dwarka", "Rohini", "Saket", "Janakpuri"
        ),
        "Karnataka" to listOf(
            "Bengaluru", "Mysuru", "Mangaluru", "Hubballi-Dharwad", "Belagavi",
            "Kalaburagi", "Ballari", "Vijayapura", "Shivamogga", "Tumakuru", "Udupi"
        ),
        "Gujarat" to listOf(
            "Ahmedabad", "Surat", "Vadodara", "Rajkot", "Bhavnagar", "Jamnagar",
            "Gandhinagar", "Junagadh", "Anand", "Navsari", "Vapi", "Bharuch"
        ),
        "Tamil Nadu" to listOf(
            "Chennai", "Coimbatore", "Madurai", "Tiruchirappalli", "Salem", "Tiruppur",
            "Erode", "Vellore", "Thoothukudi", "Tirunelveli", "Thanjavur", "Hosur"
        ),
        "Telangana" to listOf(
            "Hyderabad", "Warangal", "Nizamabad", "Karimnagar", "Khammam",
            "Ramagundam", "Mahbubnagar", "Secunderabad"
        ),
        "Uttar Pradesh" to listOf(
            "Lucknow", "Noida", "Greater Noida", "Ghaziabad", "Kanpur", "Varanasi",
            "Agra", "Prayagraj", "Meerut", "Bareilly", "Aligarh", "Moradabad", "Gorakhpur"
        ),
        "Rajasthan" to listOf(
            "Jaipur", "Jodhpur", "Udaipur", "Kota", "Ajmer", "Bikaner", "Alwar", "Bhilwara"
        ),
        "West Bengal" to listOf(
            "Kolkata", "Howrah", "Siliguri", "Durgapur", "Asansol", "Kharagpur", "Haldia"
        ),
        "Madhya Pradesh" to listOf(
            "Indore", "Bhopal", "Jabalpur", "Gwalior", "Ujjain", "Sagar", "Rewa", "Satna"
        ),
        "Andhra Pradesh" to listOf(
            "Visakhapatnam", "Vijayawada", "Guntur", "Tirupati", "Nellore", "Kurnool", "Rajahmundry"
        ),
        "Bihar" to listOf(
            "Patna", "Gaya", "Bhagalpur", "Muzaffarpur", "Purnia", "Darbhanga", "Begusarai"
        ),
        "Punjab" to listOf(
            "Ludhiana", "Amritsar", "Jalandhar", "Patiala", "Bathinda", "Mohali", "Pathankot"
        ),
        "Haryana" to listOf(
            "Gurugram", "Faridabad", "Panipat", "Ambala", "Karnal", "Hisar", "Rohtak", "Sonipat"
        ),
        "Kerala" to listOf(
            "Kochi", "Thiruvananthapuram", "Kozhikode", "Thrissur", "Kollam", "Kannur", "Alappuzha"
        ),
        "Odisha" to listOf(
            "Bhubaneswar", "Cuttack", "Rourkela", "Puri", "Sambalpur", "Berhampur"
        ),
        "Assam" to listOf(
            "Guwahati", "Silchar", "Dibrugarh", "Jorhat", "Nagaon", "Tezpur"
        ),
        "Jharkhand" to listOf(
            "Ranchi", "Jamshedpur", "Dhanbad", "Bokaro", "Hazaribagh", "Deoghar"
        ),
        "Chhattisgarh" to listOf(
            "Raipur", "Bhilai", "Bilaspur", "Korba", "Durg", "Rajnandgaon"
        ),
        "Uttarakhand" to listOf(
            "Dehradun", "Haridwar", "Rishikesh", "Haldwani", "Roorkee", "Nainital"
        ),
        "Himachal Pradesh" to listOf(
            "Shimla", "Manali", "Dharamshala", "Solan", "Mandi", "Kullu"
        ),
        "Goa" to listOf(
            "Panaji", "Margao", "Vasco da Gama", "Mapusa", "Ponda"
        ),
        "Chandigarh" to listOf("Chandigarh"),
        "Jammu and Kashmir" to listOf("Srinagar", "Jammu", "Anantnag", "Baramulla", "Udhampur"),
        "Puducherry" to listOf("Puducherry", "Karaikal", "Mahe", "Yanam"),
        "Tripura" to listOf("Agartala", "Udaipur", "Dharmanagar"),
        "Meghalaya" to listOf("Shillong", "Tura", "Jowai"),
        "Manipur" to listOf("Imphal", "Thoubal", "Churachandpur"),
        "Nagaland" to listOf("Kohima", "Dimapur", "Mokokchung"),
        "Arunachal Pradesh" to listOf("Itanagar", "Naharlagun", "Pasighat", "Tawang"),
        "Mizoram" to listOf("Aizawl", "Lunglei", "Champhai"),
        "Sikkim" to listOf("Gangtok", "Namchi", "Gyalshing"),
        "Ladakh" to listOf("Leh", "Kargil"),
        "Andaman and Nicobar Islands" to listOf("Port Blair", "Diglipur"),
        "Dadra and Nagar Haveli and Daman and Diu" to listOf("Silvassa", "Daman", "Diu"),
        "Lakshadweep" to listOf("Kavaratti", "Agatti")
    )

    val allStates: List<String> = statesAndCities.keys.toList()

    fun citiesForState(stateName: String): List<String> {
        return statesAndCities[stateName] ?: emptyList()
    }
}
