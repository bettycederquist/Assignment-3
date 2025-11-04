import java.util.Scanner;
public class App {
 public static void main(String[] args) {
 Scanner myScanner = new Scanner(System.in);
 System.out.println("Please enter your first name");
 String name = myScanner.nextLine();
 System.out.println("Please enter your last name");
String lastName = myScanner.nextLine();

String output = "Hello " + lastName + " " + name ;
System.out.println(output);
}
}