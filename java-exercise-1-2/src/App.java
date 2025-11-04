import java.util.Scanner;
public class App {
 public static void main(String[] args) {
 Scanner myScanner = new Scanner(System.in);
 System.out.println("Please enter your name");
 String name = myScanner.nextLine();
 String output = "Hello " + name + " and Welcome to SYSA21, Software Development!";
 System.out.println(output);
 }
}