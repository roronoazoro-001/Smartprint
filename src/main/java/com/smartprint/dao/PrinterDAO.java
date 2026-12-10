package com.smartprint.dao;

import com.smartprint.database.LocalStore;
import com.smartprint.model.Printer;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

public class PrinterDAO {
    public List<Printer> findAll() throws SQLException {
        return LocalStore.loadList("printers.json", Printer.class);
    }

    public Optional<Printer> findById(int printerId) throws SQLException {
        return findAll().stream().filter(p -> p.getPrinterId() == printerId).findFirst();
    }

    public Optional<Printer> findBySystemServiceName(String serviceName) throws SQLException {
        return findAll().stream().filter(p -> serviceName.equals(p.getSystemServiceName())).findFirst();
    }

    public Optional<Printer> findDefaultPrinter() throws SQLException {
        return findAll().stream().filter(Printer::isDefault).findFirst();
    }

    public Printer createPrinter(Printer printer) throws SQLException {
        try {
            List<Printer> printers = findAll();
            int maxId = printers.stream().mapToInt(Printer::getPrinterId).max().orElse(0);
            printer.setPrinterId(maxId + 1);
            printers.add(printer);
            LocalStore.saveList("printers.json", printers);
            return printer;
        } catch (IOException e) { throw new SQLException(e); }
    }

    public void updatePrinter(Printer printer) throws SQLException {
        try {
            List<Printer> printers = findAll();
            for (int i = 0; i < printers.size(); i++) {
                if (printers.get(i).getPrinterId() == printer.getPrinterId()) printers.set(i, printer);
            }
            LocalStore.saveList("printers.json", printers);
        } catch (IOException e) { throw new SQLException(e); }
    }

    public void updateStatus(int printerId, Printer.PrinterStatus status) throws SQLException {
        try {
            List<Printer> printers = findAll();
            for (Printer p : printers) {
                if (p.getPrinterId() == printerId) p.setStatus(status);
            }
            LocalStore.saveList("printers.json", printers);
        } catch (IOException e) { throw new SQLException(e); }
    }

    public void setDefaultPrinter(int printerId) throws SQLException {
        try {
            List<Printer> printers = findAll();
            for (Printer p : printers) p.setDefault(p.getPrinterId() == printerId);
            LocalStore.saveList("printers.json", printers);
        } catch (IOException e) { throw new SQLException(e); }
    }

    public void deletePrinter(int printerId) throws SQLException {
        try {
            List<Printer> printers = findAll();
            printers.removeIf(p -> p.getPrinterId() == printerId);
            LocalStore.saveList("printers.json", printers);
        } catch (IOException e) { throw new SQLException(e); }
    }
}
