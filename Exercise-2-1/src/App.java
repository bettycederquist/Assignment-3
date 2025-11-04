
// App.java
public class App {
    public static void main(String[] args) {

        Person person1 = new Person();
        Person person2 = new Person();

        person1.setName("Joe");
        person1.setAddress("Lund");

        person2.setName("Dan");
        person2.setAddress("Malmö");

        String nameFirst = person1.getName();
        String addressSecond = person2.getAddress();

        System.out.println(nameFirst);
        System.out.println(addressSecond);
    }
}
