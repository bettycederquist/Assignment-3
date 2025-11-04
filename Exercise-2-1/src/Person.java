
public class Person {
    private String name;
    private String address;
    
    public String getName () {
        return name; 
    }

    public String getAddress () {
        return address; 
    }

    public void setName (String name) {
        this.name = name;
    }

    public void setAddress (String address) {
        this.address = address;
    }

    public static void main(String[] args) {
        Person person = new Person();
        person.setName("John Doe");
        person.setAddress("123 Main St");
        System.out.println("Name: " + person.getName());
        System.out.println("Address: " + person.getAddress());
    }
}